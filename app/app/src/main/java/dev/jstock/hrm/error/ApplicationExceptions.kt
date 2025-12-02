package dev.jstock.hrm.error

import no.nordicsemi.android.kotlin.ble.client.main.service.ClientBleGattCharacteristic

sealed class ApplicationExceptions : Exception() {
    class NoDeviceSelected : ApplicationExceptions()
    class NoPermission : ApplicationExceptions()
    class ServicesNotFound : ApplicationExceptions()
    class HeartRateServiceError: ApplicationExceptions()
    class ECGServiceError(val control: ClientBleGattCharacteristic): ApplicationExceptions()
    class UnknownError: ApplicationExceptions()
}