package dev.jstock.hrm.permission_managers

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import dev.jstock.hrm.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

data class Permission(val name: String, val manifest: String)

@Composable
fun rememberPermissionState(permissions: List<Permission>): List<PermissionState> {

    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    val coroutineScope = rememberCoroutineScope()

    val permissionStates = mutableListOf<PermissionState>()

    for (permission in permissions) {
        val permissionState = remember(permission) {
            PermissionState(permission.name, permission.manifest, context, coroutineScope)
        }

        // NeverAskAgain datastore watcher
        LaunchedEffect(permission) {
            context.dataStore.data.map { preferences ->
                preferences[permissionState.storageKey] ?: false
            }.collect { value ->
                permissionState.neverAskAgain = value
            }
        }

        // Permission requester
        val permissionLauncher =
            rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                permissionState.refreshPermission()
            }

        DisposableEffect(permissionState, permissionLauncher) {
            permissionState.launcher = permissionLauncher

            onDispose {
                permissionState.launcher = null
            }
        }

        // Lifecycle status update
        val lifecycleObserver = remember(permissionState) {
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME && !permissionState.granted) {
                    permissionState.refreshPermission()
                }
            }
        }

        DisposableEffect(lifecycle, lifecycleObserver) {
            lifecycle.addObserver(lifecycleObserver)
            onDispose { lifecycle.removeObserver(lifecycleObserver) }
        }

        permissionStates.add(permissionState)
    }

    return permissionStates
}

class PermissionState(
    val name: String,
    val permission: String,
    private val context: Context,
    private val coroutineScope: CoroutineScope
) {

    var granted by mutableStateOf(checkPermission())
    var shouldShowRationale by mutableStateOf(checkRationale())
    var neverAskAgain by mutableStateOf(false)

    internal val storageKey = booleanPreferencesKey(permission)
    internal var launcher: ManagedActivityResultLauncher<String, Boolean>? = null

    fun requestPermission() {
        launcher?.launch(permission)
        setAskedBefore()
    }

    internal fun refreshPermission() {
        granted = checkPermission()
        shouldShowRationale = checkRationale()
    }

    private fun checkPermission(): Boolean {
        return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun checkRationale(): Boolean {
        return context.findActivity().shouldShowRequestPermissionRationale(permission)
    }

    private fun setAskedBefore() {
        coroutineScope.launch {
            context.dataStore.edit { preferences ->
                preferences[storageKey] = true
            }
        }

    }
}

private fun Context.findActivity(): Activity {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    throw IllegalStateException("Couldn't find activity")
}