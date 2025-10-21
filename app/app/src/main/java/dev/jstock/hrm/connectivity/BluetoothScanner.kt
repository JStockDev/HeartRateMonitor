package dev.jstock.hrm.connectivity

import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

import kotlinx.coroutines.flow.update


data class BluetoothScanData(
    var isScanning: Boolean = false,
    var foundDevices: List<BluetoothUtils.BluetoothLeDevice> = listOf()
)

class BluetoothScanVM(application: Application) : AndroidViewModel(application) {
    private val application: Application = getApplication()

    private var internalUiState = MutableStateFlow(BluetoothScanData())
    val uiState = internalUiState.asStateFlow()

    private val manager =
        application.applicationContext.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter: BluetoothAdapter = manager.adapter

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            super.onScanResult(callbackType, result)

            if (!BluetoothUtils.checkBlScanPermission(application)) return
            if (!internalUiState.value.isScanning) return

            val device = BluetoothUtils.BluetoothLeDevice(
                result.device.name ?: return,
                result.device.address ?: return
            )

            internalUiState.update { data ->
                val foundDevices = data.foundDevices.toMutableList()
                if (!foundDevices.contains(device)) {
                    foundDevices.add(device)
                }

                data.copy(foundDevices = foundDevices.toList())
            }
        }
    }

    fun startScanning() {
        if (!BluetoothUtils.checkBlScanPermission(application)) return

        val scanner = adapter.bluetoothLeScanner ?: return

        val heartRateServiceFilter = ScanFilter.Builder().setManufacturerData(0x6B, null).build()
        val scanSettings =
            ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED).build()


        scanner.startScan(listOf(heartRateServiceFilter), scanSettings, scanCallback)
        internalUiState.update { it.copy(isScanning = true) }
    }

    fun stopScanning() {
        if (!BluetoothUtils.checkBlScanPermission(application)) return

        val scanner = adapter.bluetoothLeScanner ?: return
        scanner.stopScan(scanCallback)

        internalUiState.update { it.copy(isScanning = false, foundDevices = listOf()) }
    }
}