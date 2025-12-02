@file:OptIn(ExperimentalTime::class)

package dev.jstock.hrm.bluetooth_view_models

import android.app.Application
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import dev.jstock.hrm.database.HrDatabase
import dev.jstock.hrm.database.HrPoint
import dev.jstock.hrm.database.HrSession
import dev.jstock.hrm.error.ApplicationExceptions
import dev.jstock.hrm.repo.BluetoothRepository
import dev.jstock.hrm.repo.DataStoreRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.subscribe
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus
import no.nordicsemi.android.kotlin.ble.client.main.callback.ClientBleGatt
import no.nordicsemi.android.kotlin.ble.client.main.service.ClientBleGattCharacteristic
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.ExperimentalTime
import kotlin.time.Instant


class BluetoothManagerVM(
    private val application: Application,
    private val bluetoothRepository: BluetoothRepository,
    private val dataStoreRepository: DataStoreRepository
) : ViewModel() {

    @Suppress("UNCHECKED_CAST")
    companion object {
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                val application = checkNotNull(extras[APPLICATION_KEY])
                val bluetoothRepository = BluetoothRepository()
                val dataStoreRepository = DataStoreRepository()

                return BluetoothManagerVM(
                    application,
                    bluetoothRepository,
                    dataStoreRepository
                ) as T
            }
        }
    }

    private val hrPointDao = HrDatabase.get(application).hrPointDao()
    private val hrSessionDao = HrDatabase.get(application).hrSessionDao()

    private val internalUiState = MutableStateFlow(BluetoothServiceManagerData())
    private var internalState = InternalState()

    val uiState = internalUiState.asStateFlow()

    init {
        runBlocking { // Blocking as this is required for the app to function
            val device = dataStoreRepository.getDevice(application)
                ?: return@runBlocking

            internalUiState.update {
                it.copy(
                    selectedDevice = device
                )
            }
        }
    }

    fun setSelectedDevice(device: Pair<String, String>) {
        if (internalState.deviceConnection != null) {
            stopMonitoring()
        }
        internalUiState.update { it.copy(selectedDevice = device) }
        viewModelScope.launch {
            dataStoreRepository.writeDevice(application, device)
        }
    }

    fun startMonitoring() {
        if (internalUiState.value.monitoringState != MonitoringStatus.Disconnected) return

        val device = internalUiState.value.selectedDevice

        if (device == null) {
            internalUiState.update {
                it.copy(
                    monitoringState = MonitoringStatus.Error(
                        ApplicationExceptions.NoDeviceSelected()
                    )
                )
            }

            return
        }

        val (_, deviceAddress) = device

        internalUiState.update { it.copy(monitoringState = MonitoringStatus.Connecting) }
        viewModelScope.launch {
            try {
                if (!bluetoothRepository.checkBluetoothPermission(application)) throw ApplicationExceptions.NoPermission()

                internalState.deviceConnection = bluetoothRepository.openDeviceConnection(
                    application,
                    viewModelScope,
                    deviceAddress
                )

                val (hrService, pmdControl, pmdData) = bluetoothRepository.findHeartRateServices(
                    internalState.deviceConnection!!
                ) ?: throw ApplicationExceptions.ServicesNotFound()

                internalState.pmdControlCharacteristic = pmdControl

                val rawHrFlow = bluetoothRepository.enableHrMonitoring(hrService)
                    ?: throw ApplicationExceptions.HeartRateServiceError()
                val rawEcgFlow =
                    bluetoothRepository.enableECGMonitoring(viewModelScope, pmdControl, pmdData)
                        ?: throw ApplicationExceptions.ECGServiceError(pmdControl)


                val hrFlow = rawHrFlow.map { data ->
                    val hr = data.first

                    val maxHr = if (hr > internalState.maxHr) {
                        internalState.maxHr = hr

                        hr
                    } else {
                        internalState.maxHr
                    }

                    internalState.avgHrList.add(hr)
                    val avgHr = internalState.avgHrList.sum() / internalState.avgHrList.size

                    HeartRateStats(hr, maxHr, avgHr)
                }

                val currentHr = hrFlow.stateIn(viewModelScope)

                val ecgFlow = rawEcgFlow.map { data ->
                    val frequency = 130 // Polar H10 Sample Rate

                    val currentTime = Clock.System.now()
                    val startTimeStamp = if (internalState.previousEcgTimestamp == null) {
                        currentTime.minus(1, DateTimeUnit.SECOND)
                    } else {
                        internalState.previousEcgTimestamp!!
                    }

                    val dataPointOffset = (currentTime - startTimeStamp) / frequency
                    var currentOffset = Duration.ZERO

                    val ecgPoints = mutableListOf<HrPoint>()

                    for (rawEcgPoint in data) {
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
                            heartRate = currentHr.value.hr
                        )

                        ecgPoints.add(ecgPoint)
                        currentOffset += dataPointOffset

                    }

                    hrPointDao.insertPoints(ecgPoints)
                    internalState.previousEcgTimestamp = currentTime

                    ecgPoints.toList()
                }

                internalState.heartRateCollection = viewModelScope.launch {
                    hrFlow.combine(ecgFlow) { hrFlow, ecgFlow ->
                        HeartRateData(hrFlow, ecgFlow)
                    }.collect { data ->
                        internalUiState.update { it.copy(heartRateData = data) }
                    }
                }

                internalUiState.update {
                    it.copy(
                        monitoringState = MonitoringStatus.Connected
                    )
                }

            } catch (exception: ApplicationExceptions) {
                if (exception is ApplicationExceptions.ECGServiceError) {
                    // Not sure if this is required, but this is for safety
                    // According to docs, if ECG is not disabled, then the band will not sleep until it is dead
                    bluetoothRepository.disableECGMonitoring(viewModelScope, exception.control)
                }

                closeLeConnection()
                internalUiState.update { it.copy(monitoringState = MonitoringStatus.Error(exception)) }
            } catch (exception: Exception) {
                Log.e("Monitoring error", exception.toString())

                closeLeConnection()
                internalUiState.update {
                    it.copy(
                        monitoringState = MonitoringStatus.Error(
                            ApplicationExceptions.UnknownError()
                        )
                    )
                }
            }
        }
    }

    fun stopMonitoring() {
        if (internalUiState.value.monitoringState != MonitoringStatus.Connected) return
        internalUiState.update { it.copy(monitoringState = MonitoringStatus.Disconnecting) }

        viewModelScope.launch {
            // This should never happen? because bl monitoring would have required the permission anyway?
            if (!bluetoothRepository.checkBluetoothPermission(application)) throw ApplicationExceptions.NoPermission()
            val pmdControl = internalState.pmdControlCharacteristic ?: return@launch

            Log.d("ECG Stop", "Stopping")
            bluetoothRepository.disableECGMonitoring(
                viewModelScope,
                pmdControl
            )
            Log.d("ECG Stop", "Stopped")

            val hrPoints = hrPointDao.getAllECGData()
            val hrSession = HrSession(
                name = "Session test",
                startDate = hrPoints.first().timestamp,
                endDate = hrPoints.last().timestamp,
                data = hrPoints
            )

            hrSessionDao.insertSession(hrSession)

            internalUiState.update {
                it.copy(monitoringState = MonitoringStatus.Disconnected)
            }
        }
    }

    fun dismissError() {
        internalUiState.update { it.copy(monitoringState = MonitoringStatus.Disconnected) }
    }

    private fun closeLeConnection() {
        hrPointDao.clear()

        internalState.heartRateCollection?.cancel()
        internalState.heartRateCollection = null

        internalState.pmdControlCharacteristic = null
        internalState.deviceConnection?.close()
        internalState.deviceConnection = null

        internalState.previousEcgTimestamp = null
        internalState.maxHr = 0
        internalState.avgHrList = mutableListOf()

        internalUiState.update {
            it.copy(
                heartRateData = null
            )
        }
    }
}


data class BluetoothServiceManagerData(
    val selectedDevice: Pair<String, String>? = null,
    val monitoringState: MonitoringStatus = MonitoringStatus.Disconnected,
    val heartRateData: HeartRateData? = null
)

private data class InternalState(
    var deviceConnection: ClientBleGatt? = null,
    var pmdControlCharacteristic: ClientBleGattCharacteristic? = null,
    var heartRateCollection: Job? = null,

    var previousEcgTimestamp: Instant? = null,
    var maxHr: Int = 0,
    var avgHrList: MutableList<Int> = mutableListOf()
)

sealed class MonitoringStatus() {
    object Disconnected : MonitoringStatus()
    object Connecting : MonitoringStatus()
    object Connected : MonitoringStatus()
    object Disconnecting : MonitoringStatus()
    class Error(exceptions: ApplicationExceptions) : MonitoringStatus()
}

data class HeartRateStats(
    val hr: Int,
    val maxHr: Int,
    val avgHr: Int
)

data class HeartRateData(
    val hr: HeartRateStats,
    val ecg: List<HrPoint>
)