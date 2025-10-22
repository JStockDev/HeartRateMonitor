@file:OptIn(ExperimentalTime::class)

package dev.jstock.hrm.connectivity

import android.app.Application
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jstock.hrm.dataStore
import dev.jstock.hrm.database.HrDatabase
import dev.jstock.hrm.database.HrPoint
import dev.jstock.hrm.database.HrSession
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus
import no.nordicsemi.android.kotlin.ble.client.main.callback.ClientBleGatt
import no.nordicsemi.android.kotlin.ble.client.main.service.ClientBleGattCharacteristic
import no.nordicsemi.android.kotlin.ble.core.data.BleGattConnectOptions
import no.nordicsemi.android.kotlin.ble.core.data.util.DataByteArray
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

val CCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

val HR_SERVICE_UUID: UUID = UUID.fromString("0000180D-0000-1000-8000-00805F9B34FB")
val HR_MEASUREMENT_UUID: UUID = UUID.fromString("00002A37-0000-1000-8000-00805F9B34FB")
val PMD_SERVICE_UUID: UUID = UUID.fromString("fb005c80-02e7-f387-1cad-8acd2d8df0c8")
val PMD_CTRL_UUID: UUID = UUID.fromString("fb005c81-02e7-f387-1cad-8acd2d8df0c8")
val PMD_DATA_UUID: UUID = UUID.fromString("fb005c82-02e7-f387-1cad-8acd2d8df0c8")

class BluetoothServiceManagerVM(application: Application) : AndroidViewModel(application) {

    private val DEVICE_NAME_KEY = stringPreferencesKey("device_name")
    private val DEVICE_ADDRESS_KEY = stringPreferencesKey("device_address")

    private val application: Application = getApplication()
    private val hrPointDao = HrDatabase.get(application).hrPointDao()
    private val hrSessionDao = HrDatabase.get(application).hrSessionDao()

    private val internalUiState = MutableStateFlow(BluetoothServiceManagerData())
    private var internalState = InternalState()

    val uiState = internalUiState.asStateFlow()

    init {
        // Blocking as this is required for the app to function
        runBlocking {
            val deviceName =
                application.dataStore.data.map { preferences -> preferences[DEVICE_NAME_KEY] }
                    .first()
            val deviceAddress =
                application.dataStore.data.map { preferences -> preferences[DEVICE_ADDRESS_KEY] }
                    .first()

            if (deviceName != null && deviceAddress != null) {
                internalUiState.update {
                    it.copy(
                        selectedDevice = BluetoothUtils.BluetoothLeDevice(
                            deviceName,
                            deviceAddress
                        )
                    )
                }
            }
        }
    }

    fun setSelectedDevice(device: BluetoothUtils.BluetoothLeDevice) {
        if (internalState.deviceConnection != null) {
            stopMonitoring()
        }
        internalUiState.update { it.copy(selectedDevice = device) }
        viewModelScope.launch {
            application.dataStore.edit { preferences ->
                preferences[DEVICE_NAME_KEY] = device.name
                preferences[DEVICE_ADDRESS_KEY] = device.address
            }
        }
    }

    fun dismissError() {
        internalUiState.update { it.copy(monitoringState = MonitoringStatus.Disconnected) }
    }

    fun startMonitoring() {
        if (internalUiState.value.monitoringState != MonitoringStatus.Disconnected) return
        internalUiState.update { it.copy(monitoringState = MonitoringStatus.Connecting) }

        internalState.connectionJob = viewModelScope.launch {
            try {
                val device = openLeConnection()
                internalState.deviceConnection = device

                val (hrService, pmdControl, pmdData) = findServices(device)
                internalState.pmdControlCharacteristic = pmdControl

                val (hrFlow, ecgFlow) = enableMonitoring(hrService, pmdControl, pmdData)

                this.launch {
                    hrFlow.collect { data ->

                        val maxHr = if (internalUiState.value.maxHr == null) {
                            data.heartRate
                        } else if (data.heartRate > internalUiState.value.maxHr!!) {
                            data.heartRate
                        } else {
                            internalUiState.value.maxHr!!
                        }

                        internalState.avgHrList.add(data.heartRate)

                        var sumHr = 0
                        for (hr in internalState.avgHrList) {
                            sumHr += hr
                        }

                        val avgHr = sumHr / internalState.avgHrList.size

                        internalUiState.update {
                            it.copy(
                                hr = data.heartRate,
                                maxHr = maxHr,
                                avgHr = avgHr
                            )
                        }
                    }
                }

                this.launch {
                    ecgFlow.collect { ecgData ->
                        val frequency = 130 // Polar H10 Sample Rate

                        val currentTime = Clock.System.now()
                        val startTimeStamp = if (internalState.previousEcgTimestamp == null) {
                            currentTime.minus(1, DateTimeUnit.SECOND)
                        } else {
                            internalState.previousEcgTimestamp!!
                        }

                        val dataPointOffset = (currentTime - startTimeStamp) / frequency
                        var currentOffset = Duration.ZERO

                        var ecgPoints = mutableListOf<HrPoint>()

                        for (rawEcgPoint in ecgData) {

                            val pointTimestamp = startTimeStamp.plus(currentOffset)

                            // Messy type conversion
                            // At this current time kotlin.time.Instant does not properly implement Serializable for Room
                            // So I'm mixing and matching it in as I go
                            val messy = kotlinx.datetime.Instant.fromEpochSeconds(
                                pointTimestamp.epochSeconds,
                                pointTimestamp.nanosecondsOfSecond
                            )

                            val ecgPoint = HrPoint(
                                timestamp = messy,
                                ecg = rawEcgPoint,
                                heartRate = internalUiState.value.hr
                            )

                            ecgPoints.add(ecgPoint)
                            currentOffset += dataPointOffset
                        }

                        hrPointDao.insertPoints(ecgPoints)
                        internalState.previousEcgTimestamp = currentTime

                        internalUiState.update { it.copy(ecgData = ecgPoints) }
                    }
                }

                internalUiState.update {
                    it.copy(
                        monitoringState = MonitoringStatus.Connected
                    )
                }

            } catch (e: Exception) {
                Log.e("ECG", e.toString())
                internalUiState.update { it.copy(monitoringState = MonitoringStatus.Error) }
                closeLeConnection()
            }
        }
    }

    fun cancelLeConnection() {
        if (internalUiState.value.monitoringState != MonitoringStatus.Connecting) return

        internalState.connectionJob?.cancel()
        closeLeConnection()
        internalUiState.update { it.copy(monitoringState = MonitoringStatus.Disconnected) }
    }

    fun stopMonitoring() {
        if (internalUiState.value.monitoringState != MonitoringStatus.Connected) return
        internalUiState.update { it.copy(monitoringState = MonitoringStatus.Disconnecting) }

        viewModelScope.launch {
            try {
                val pmdControl = internalState.pmdControlCharacteristic ?: return@launch
                disableECGMonitoring(pmdControl)
            } catch (e: Exception) {
                Log.e("ECG", e.toString())
            } finally {
                val hrPoints = hrPointDao.getAllECGData()

                val hrSession = HrSession(
                    name = "Session test",
                    startDate = hrPoints.first().timestamp,
                    endDate = hrPoints.last().timestamp,
                    data = hrPoints
                )

                hrSessionDao.insertSession(hrSession)

                closeLeConnection()
                internalUiState.update { it.copy(monitoringState = MonitoringStatus.Disconnected) }
            }
        }
    }

    private suspend fun openLeConnection(): ClientBleGatt {
        if (!BluetoothUtils.checkBlConnectPermission(application)) throw Exception("No permission")
        if (internalState.deviceConnection != null) throw Exception("Device connection exists")

        val address = internalUiState.value.selectedDevice?.address
            ?: throw Exception("Device not selected")
        val device = ClientBleGatt.connect(
            application.applicationContext,
            address,
            viewModelScope,
            BleGattConnectOptions()
        )
        device.requestMtu(232)

        return device
    }

    private suspend fun findServices(device: ClientBleGatt): Triple<ClientBleGattCharacteristic, ClientBleGattCharacteristic, ClientBleGattCharacteristic> {
        val services = device.discoverServices()


        val hrService =
            services.findService(HR_SERVICE_UUID) ?: throw Exception("No heart rate service")
        val hrCharacteristic = hrService.findCharacteristic(HR_MEASUREMENT_UUID) ?: throw Exception(
            "No heart rate characteristic"
        )

        val pmdService = services.findService(PMD_SERVICE_UUID) ?: throw Exception("No PMD service")
        val pmdControlCharacteristic = pmdService.findCharacteristic(PMD_CTRL_UUID)
            ?: throw Exception("No control characteristic")
        val pmdDataCharacteristic = pmdService.findCharacteristic(PMD_DATA_UUID) ?: throw Exception(
            "No data characteristic"
        )

        return Triple(
            first = hrCharacteristic,
            second = pmdControlCharacteristic,
            third = pmdDataCharacteristic
        )
    }

    @OptIn(ExperimentalUnsignedTypes::class)
    private suspend fun enableMonitoring(
        hrMeasurement: ClientBleGattCharacteristic,
        control: ClientBleGattCharacteristic,
        data: ClientBleGattCharacteristic
    ): Pair<Flow<HeartRateServiceData>, Flow<ArrayList<Double>>> {
        if (!BluetoothUtils.checkBlConnectPermission(application)) throw Exception("No permission")

        val controlFlow = control.getNotifications()
        val rawEcgDataFlow = data.getNotifications()

        val controlResponse = viewModelScope.async {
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

        if (controlResponse.await() != DataByteArray(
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
        val rawHrFlow = hrMeasurement.getNotifications()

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

        val hrFlow = rawHrFlow.map { flowData ->
            val dataBuffer = flowData.value

            val flags = (7 downTo 0).map { bitIndex ->
                (dataBuffer[0].toInt() shr bitIndex and 1) == 1
            }.asReversed()

            val heartRate = if (!flags[0]) {
                dataBuffer[1].toInt()
            } else {
                ByteBuffer.wrap(dataBuffer.slice(1..2).toByteArray()).order(ByteOrder.LITTLE_ENDIAN)
                    .getInt()
            }

            val skinContact = if (flags[2] and flags[1]) {
                true
            } else if (flags[2] and !flags[1]) {
                false
            } else {
                null
            }

            HeartRateServiceData(heartRate, skinContact)
        }

        return Pair(hrFlow, ecgFlow)
    }

    fun getEcgFlow(): Flow<HrPoint> {
        return hrPointDao.getECGData()
    }

    @OptIn(ExperimentalUnsignedTypes::class)
    private suspend fun disableECGMonitoring(control: ClientBleGattCharacteristic) {
        if (!BluetoothUtils.checkBlConnectPermission(application)) return

        val controlFlow = control.getNotifications()
        val controlResponse = viewModelScope.async {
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
            throw Exception("Unable to disable ECG monitoring")
        }
    }

    private fun closeLeConnection() {
        hrPointDao.clear()

        internalState.hrMeasurementCharacteristic = null
        internalState.pmdControlCharacteristic = null
        internalState.deviceConnection?.close()
        internalState.deviceConnection = null
        internalState.previousEcgTimestamp = null
        internalState.avgHrList = mutableListOf()

        internalUiState.update {
            it.copy(
                ecgData = listOf(),
                hr = null,
                maxHr = null,
                avgHr = null,
                skinContact = null
            )
        }
    }
}


data class BluetoothServiceManagerData(
    var selectedDevice: BluetoothUtils.BluetoothLeDevice? = null,
    var monitoringState: MonitoringStatus = MonitoringStatus.Disconnected,
    var ecgData: List<HrPoint> = listOf(),
    var hr: Int? = null,
    var maxHr: Int? = null,
    var avgHr: Int? = null,
    val skinContact: Boolean? = null
)

private data class InternalState(
    var connectionJob: Job? = null,
    var deviceConnection: ClientBleGatt? = null,
    var hrMeasurementCharacteristic: ClientBleGattCharacteristic? = null,
    var pmdControlCharacteristic: ClientBleGattCharacteristic? = null,
    var previousEcgTimestamp: Instant? = null,
    var avgHrList: MutableList<Int> = mutableListOf()
)

enum class MonitoringStatus {
    Disconnected,
    Connecting,
    Connected,
    Disconnecting,
    Error,
}

data class HeartRateServiceData(
    val heartRate: Int,
    val skinContact: Boolean?,
)