package dev.jstock.hrm

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.lifecycleScope
import dev.jstock.hrm.database.HrDatabase
import dev.jstock.hrm.repo.BluetoothRepository
import dev.jstock.hrm.ui.GroupPermissionsOverlay
import dev.jstock.hrm.ui.NavigationHost
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

val Context.dataStore by preferencesDataStore(name = "application_preferences")

class MainActivity : ComponentActivity() {

    //I'm not making this app layout responsive, fuck that, this is painful enough as it is
    @SuppressLint("SourceLockedOrientationActivity")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Init database and datastore
        HrDatabase.get(this.applicationContext)
        lifecycleScope.launch {
            this@MainActivity.dataStore.data.first()
        }

        setContent {

            LocalActivity.current?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT

            val colours = if (isSystemInDarkTheme()) {
                dynamicDarkColorScheme(LocalContext.current)
            } else {
                dynamicLightColorScheme(LocalContext.current)
            }
            MaterialTheme(colours) {
                GroupPermissionsOverlay()
                NavigationHost()
            }
        }
    }
}
