package dev.jstock.hrm.bluetooth_view_models

import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import dev.jstock.hrm.repo.BluetoothRepository
import dev.jstock.hrm.repo.DataStoreRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

import kotlinx.coroutines.flow.update
import kotlin.collections.listOf

class DeviceScannerVM(
    private val application: Application,
    private val bluetoothRepository: BluetoothRepository
) : ViewModel() {

    @Suppress("UNCHECKED_CAST")
    companion object {
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                val application = checkNotNull(extras[APPLICATION_KEY])
                val bluetoothRepository = BluetoothRepository()

                return DeviceScannerVM(application, bluetoothRepository) as T
            }
        }
    }

    private var internalUiState = MutableStateFlow<List<Pair<String, String>>>(listOf())
    val uiState = internalUiState.asStateFlow()

    private var isScanning = false

    private val manager =
        application.applicationContext.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter: BluetoothAdapter = manager.adapter

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            super.onScanResult(callbackType, result)

            if (!bluetoothRepository.checkBluetoothPermission(application)) return
            if (!isScanning) return

            val device = Pair(
                result.device.name ?: return,
                result.device.address ?: return
            )

            internalUiState.update { data ->
                val foundDevices = data.toMutableList()
                if (!foundDevices.contains(device)) {
                    foundDevices.add(device)
                }


                foundDevices.toList()
            }
        }
    }

    fun startScanning() {
        if (!bluetoothRepository.checkBluetoothPermission(application)) return

        val scanner = adapter.bluetoothLeScanner ?: return

        val heartRateServiceFilter = ScanFilter.Builder().setManufacturerData(0x6B, null).build()
        val scanSettings =
            ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED).build()


        scanner.startScan(listOf(heartRateServiceFilter), scanSettings, scanCallback)
        isScanning = true
    }

    fun stopScanning() {
        if (!bluetoothRepository.checkBluetoothPermission(application)) return

        val scanner = adapter.bluetoothLeScanner ?: return
        scanner.stopScan(scanCallback)
        isScanning = false

        internalUiState.update { listOf() }
    }
}