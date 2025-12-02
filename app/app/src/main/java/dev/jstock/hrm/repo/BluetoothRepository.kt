package dev.jstock.hrm.repo

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.annotation.RequiresPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import no.nordicsemi.android.kotlin.ble.client.main.callback.ClientBleGatt
import no.nordicsemi.android.kotlin.ble.client.main.service.ClientBleGattCharacteristic
import no.nordicsemi.android.kotlin.ble.core.data.BleGattConnectOptions
import no.nordicsemi.android.kotlin.ble.core.data.util.DataByteArray
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

// Bluetooth LE heart rate services
val HR_SERVICE_UUID: UUID = UUID.fromString("0000180D-0000-1000-8000-00805F9B34FB")
val HR_MEASUREMENT_UUID: UUID = UUID.fromString("00002A37-0000-1000-8000-00805F9B34FB")

// Bluetooth LE polar ECG services
val PMD_SERVICE_UUID: UUID = UUID.fromString("fb005c80-02e7-f387-1cad-8acd2d8df0c8")
val PMD_CTRL_UUID: UUID = UUID.fromString("fb005c81-02e7-f387-1cad-8acd2d8df0c8")
val PMD_DATA_UUID: UUID = UUID.fromString("fb005c82-02e7-f387-1cad-8acd2d8df0c8")

class BluetoothRepository() {

    fun checkBluetoothPermission(context: Context): Boolean {
        val btScan =
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        val btConnect =
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

        return btScan && btConnect
    }

    suspend fun openDeviceConnection(
        context: Context,
        coroutineScope: CoroutineScope,
        deviceAddress: String
    ): ClientBleGatt {
        val device =
            ClientBleGatt.connect(context, deviceAddress, coroutineScope, BleGattConnectOptions())
        device.requestMtu(232)

        return device
    }

    suspend fun findHeartRateServices(device: ClientBleGatt): Triple<ClientBleGattCharacteristic, ClientBleGattCharacteristic, ClientBleGattCharacteristic>? {
        val services = device.discoverServices()

        val hrService =
            services.findService(HR_SERVICE_UUID)
        val hrCharacteristic = hrService?.findCharacteristic(HR_MEASUREMENT_UUID)

        val pmdService = services.findService(PMD_SERVICE_UUID)
        val pmdControlCharacteristic = pmdService?.findCharacteristic(PMD_CTRL_UUID)
        val pmdDataCharacteristic = pmdService?.findCharacteristic(PMD_DATA_UUID)

        return if (hrCharacteristic != null && pmdControlCharacteristic != null && pmdDataCharacteristic != null) {
            Triple(
                hrCharacteristic,
                pmdControlCharacteristic,
                pmdDataCharacteristic
            )
        } else {
            null
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    @OptIn(ExperimentalUnsignedTypes::class)
    suspend fun enableHrMonitoring(
        hrService: ClientBleGattCharacteristic
    ): Flow<Pair<Int, Boolean?>>? {
        try {
            val rawHrFlow = hrService.getNotifications()
            val hrFlow = rawHrFlow.map { flowData ->
                val dataBuffer = flowData.value

                val flags = (7 downTo 0).map { bitIndex ->
                    (dataBuffer[0].toInt() shr bitIndex and 1) == 1
                }.asReversed()

                val heartRate = if (!flags[0]) {
                    dataBuffer[1].toInt()
                } else {
                    ByteBuffer.wrap(dataBuffer.slice(1..2).toByteArray())
                        .order(ByteOrder.LITTLE_ENDIAN)
                        .getInt()
                }

                val skinContact = if (flags[2] and flags[1]) {
                    true
                } else if (flags[2] and !flags[1]) {
                    false
                } else {
                    null
                }

                Pair(heartRate, skinContact)
            }

            return hrFlow
        } catch (e: Error) {
            Log.e("HR error", e.toString())
            return null
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    @OptIn(ExperimentalUnsignedTypes::class)
    suspend fun enableECGMonitoring(
        coroutineScope: CoroutineScope,
        control: ClientBleGattCharacteristic,
        data: ClientBleGattCharacteristic
    ): Flow<ArrayList<Double>>? {

        try {
            val controlFlow = control.getNotifications()
            val rawEcgDataFlow = data.getNotifications()

            val controlResponseScope = coroutineScope.async {
                controlFlow.first()
            }

            val enableHr = ubyteArrayOf(
                0x02u,
                0x00u,
                0x00u,
                0x01u,
                0x82u,
                0x00u,
                0x01u,
                0x01u,
                0x0Eu,
                0x00u
            ).toByteArray()

            control.write(DataByteArray(enableHr))

            val controlResponse = controlResponseScope.await()
            if (controlResponse != DataByteArray(
                    ubyteArrayOf(
                        0xF0u,
                        0x02u,
                        0x00u,
                        0x00u,
                        0x00u,
                        0x00u
                    ).toByteArray()

                )
            ) {
                throw Exception("Unable to enable ECG monitoring")
            }

            val ecgFlow = rawEcgDataFlow.map { flowData ->
                val dataBuffer = flowData.value
                val rawEcgData = dataBuffer.copyOfRange(10, dataBuffer.size)
                val parsedEcgData = arrayListOf<Double>()

                var i = 0
                while (i < rawEcgData.size) {
                    val rawEcgBytes = rawEcgData.copyOfRange(i, i + 3)
                    val ecgMv =
                        ((rawEcgBytes[1].toInt() shl 8) or (rawEcgBytes[0].toInt() and 0xFF)).toShort()
                            .toDouble() / 1000
                    parsedEcgData.add(ecgMv)

                    i += 3
                }

                parsedEcgData
            }

            return ecgFlow
        } catch (_: Error) {
            return null
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    @OptIn(ExperimentalUnsignedTypes::class)
    suspend fun disableECGMonitoring(coroutineScope: CoroutineScope, control: ClientBleGattCharacteristic) {
        val controlFlow = control.getNotifications()
        val controlResponse = coroutineScope.async {
            controlFlow.first()
        }
        val enableHr = ubyteArrayOf(
            0x03u,
            0x00u
        ).toByteArray()

        control.write(DataByteArray(enableHr))

        if (controlResponse.await() != DataByteArray(
                ubyteArrayOf(
                    0xF0u,
                    0x03u,
                    0x00u,
                    0x00u,
                    0x00u
                ).toByteArray()
            )
        ) {
            Log.d("Disable ECG", "error thrown?")
        }
    }
}