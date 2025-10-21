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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import dev.jstock.hrm.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun rememberGroupPermissions(name: String, manifest: List<String>): GroupPermissionState {

    val context = LocalContext.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val coroutineScope = rememberCoroutineScope()

    val permissionStates = manifest.map { permission -> SinglePermissionState(permission, context) }

    val groupPermissionState = remember(manifest) {
        GroupPermissionState(name, permissionStates, context, coroutineScope)
    }

    // DataStore watcher
    LaunchedEffect(manifest) {
        context.dataStore.data.map { preferences ->
            preferences[groupPermissionState.storageKey] ?: false
        }.collect { value ->
            groupPermissionState.neverAskAgain = value
        }
    }

    // Permission requester
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            for (permission in groupPermissionState.permissions) {
                permission.refreshPermission()
            }
        }

    DisposableEffect(groupPermissionState, permissionLauncher) {
        groupPermissionState.launcher = permissionLauncher
        onDispose {
            groupPermissionState.launcher = null
        }
    }

    // Permission status observer
    val lifecycleObserver = remember(manifest) {
        LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && !groupPermissionState.allGranted) {
                for (permission in groupPermissionState.permissions) {
                    permission.refreshPermission()
                }
            }
        }
    }

    DisposableEffect(lifecycle, lifecycleObserver) {
        lifecycle.addObserver(lifecycleObserver)
        onDispose { lifecycle.removeObserver(lifecycleObserver) }
    }

    return groupPermissionState
}

class GroupPermissionState(
    val name: String,
    val permissions: List<SinglePermissionState>,
    private val context: Context,
    private val coroutineScope: CoroutineScope
) {
    val storageKey = booleanPreferencesKey(name)
    internal var launcher: ManagedActivityResultLauncher<Array<String>, Map<String, @JvmSuppressWildcards Boolean>>? =
        null

    val allGranted by derivedStateOf {
        permissions.all { permission -> permission.granted } ||
                revokedPermissions.isEmpty()
    }

    val shouldShowRationale by derivedStateOf {
        permissions.any { it.shouldShowRationale } &&
                permissions.none { !it.granted && !it.shouldShowRationale }
    }

    var neverAskAgain by mutableStateOf(false)

    val revokedPermissions by derivedStateOf {
        permissions.filter { permission -> !permission.granted }
    }

    fun requestPermissions() {
        launcher?.launch(permissions.map { permission -> permission.permission }.toTypedArray())
        setAskedBefore()
    }

    private fun setAskedBefore() {
        coroutineScope.launch {
            context.dataStore.edit { preferences ->
                preferences[storageKey] = true
            }
        }
    }
}

class SinglePermissionState(
    val permission: String,
    private val context: Context
) {
    var granted by mutableStateOf(checkPermission())
    var shouldShowRationale by mutableStateOf(checkRationale())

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
}

private fun Context.findActivity(): Activity {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    throw IllegalStateException("Couldn't find activity")
}