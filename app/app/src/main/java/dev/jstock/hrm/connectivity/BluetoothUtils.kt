package dev.jstock.hrm.connectivity

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothAdapter.ACTION_STATE_CHANGED
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import kotlinx.serialization.Serializable
import java.nio.ByteBuffer
import java.nio.ByteOrder

object BluetoothUtils {
    @Serializable
    data class BluetoothLeDevice(
        val name: String,
        val address: String
    )

    fun checkBlScanPermission(application: Application): Boolean =
        application.applicationContext.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED

    fun checkBlConnectPermission(application: Application): Boolean =
        application.applicationContext.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    @Composable
    fun bluetoothState(): Boolean {
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current

        val manager =
            context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter: BluetoothAdapter = manager.adapter

        var currentState by remember { mutableStateOf(adapter.isEnabled) }

        DisposableEffect(lifecycleOwner) {
            val broadcastReceiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    when (intent.getIntExtra(
                        BluetoothAdapter.EXTRA_STATE,
                        BluetoothAdapter.ERROR
                    )) {
                        BluetoothAdapter.STATE_ON -> currentState = true
                        BluetoothAdapter.STATE_OFF -> currentState = false
                    }
                }
            }

            context.registerReceiver(
                broadcastReceiver,
                IntentFilter(ACTION_STATE_CHANGED),
                Context.RECEIVER_EXPORTED
            )

            onDispose {
                context.unregisterReceiver(broadcastReceiver)
            }
        }

        return currentState
    }

//    // Nicked from the PunchThroughBLE docs
//    private fun BluetoothGattCharacteristic.containsProperty(property: Int): Boolean =
//        properties and property != 0
//
//    fun BluetoothGattCharacteristic.isNotifiable(): Boolean =
//        containsProperty(BluetoothGattCharacteristic.PROPERTY_NOTIFY)
//
//    fun BluetoothGattCharacteristic.isIndicatable(): Boolean =
//        containsProperty(BluetoothGattCharacteristic.PROPERTY_INDICATE)

}