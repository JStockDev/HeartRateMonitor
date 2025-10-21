package dev.jstock.hrm.ui

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.zIndex
import dev.jstock.hrm.permission_managers.rememberGroupPermissions
import androidx.core.net.toUri

// Use group permissions for multiple of the same permissions, eg: different bluetooth ones which only have one request menu
// Use normal for different permissions

@Composable
fun GroupPermissionsOverlay() {
    val context = LocalContext.current

    val permissionsManager =
        rememberGroupPermissions(
            "Bluetooth",
            listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        )

    if (!permissionsManager.allGranted) {
        if (permissionsManager.shouldShowRationale) {
            PermissionDialogCard(
                title = "App permissions",
                body = "Without the nearby devices permission, this app cannot connect and monitor your heart rate from the monitor, please grant this permission to insure the applications functionality!",
                dismiss = "Grant permission",
                action = {
                    permissionsManager.requestPermissions()
                })
        } else if (permissionsManager.neverAskAgain) {
            PermissionDialogCard(
                title = "App permissions",
                body = "The nearby devices permission has not been granted, which is required for the app to function, please manually grant the permission!",
                dismiss = "Open settings",
                action = {
                    val intent =
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    intent.data = ("package:" + context.packageName).toUri()
                    context.startActivity(intent)
                })
        } else {
            PermissionDialogCard(
                title = "App permissions",
                body = "This app requires the nearby device permission in order to connect to the heart rate monitor, please grant this permission!",
                dismiss = "Grant permission",
                action = {
                    permissionsManager.requestPermissions()
                })
        }
    }
}

@Composable
fun PermissionDialogCard(title: String, body: String, dismiss: String, action: () -> Unit) {
    AlertDialog(
        modifier = Modifier.zIndex(1f),
        icon = {
            Icon(imageVector = Icons.Rounded.Info, contentDescription = "Info")
        },
        title = {
            Text(text = title)
        },
        text = {
            Text(text = body)
        },
        onDismissRequest = action,
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = action) {
                Text(text = dismiss)
            }
        }
    )
}

@Composable
fun BluetoothState(bluetoothState: Boolean) {
    if (!bluetoothState) {
        AlertDialog(
            icon = {
                Icon(imageVector = Icons.Rounded.Info, contentDescription = "Info")
            },
            title = {
                Text("Bluetooth")
            },
            text = {
                Text("Please turn on bluetooth to use this application!")
            },
            onDismissRequest = {},
            confirmButton = {}
        )
    }
}

@Composable
fun MonitoringErrorDialog(resetError: () -> Unit) {
    AlertDialog(
        icon = {
            Icon(imageVector = Icons.Rounded.Error, contentDescription = "Error")
        },
        title = {
            Text("Monitoring error")
        },
        text = {
            Text("There has been an error trying to monitor your heart rate and ECG! Please disconnect and try again!")
        },
        onDismissRequest = resetError,
        confirmButton = {
            TextButton(onClick = resetError) {
                Text("Disconnect")
            }
        }
    )
}