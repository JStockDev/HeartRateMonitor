package dev.jstock.hrm.repo

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.jstock.hrm.dataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class DataStoreRepository {
    private val deviceNameKey = stringPreferencesKey("device_name")
    private val deviceAddressKey = stringPreferencesKey("device_address")

    suspend fun getDevice(context: Context): Pair<String, String>? {
        val (deviceName, deviceAddress) = context.dataStore.data.map { preferences ->
            val name = preferences[deviceNameKey]
            val address = preferences[deviceAddressKey]

            Pair(name, address)
        }.first()

        return if (deviceName != null && deviceAddress != null) {
            Pair(deviceName, deviceAddress)
        } else {
            null
        }
    }

    suspend fun writeDevice(context: Context, device: Pair<String, String>) {
        context.dataStore.edit { preferences ->
            preferences[deviceNameKey] = device.first
            preferences[deviceAddressKey] = device.second
        }
    }
}