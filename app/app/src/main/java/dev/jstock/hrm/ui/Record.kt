package dev.jstock.hrm.ui

import android.icu.util.Calendar
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.rounded.Square
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.jstock.hrm.connectivity.BluetoothServiceManagerVM
import dev.jstock.hrm.connectivity.MonitoringStatus
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.text.format
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Preview(device = "id:pixel_8_pro")
fun Record(
    lifecycleOwner: LifecycleOwner = LocalLifecycleOwner.current,
    managerVM: BluetoothServiceManagerVM = viewModel(),
    navigateBack: () -> Unit = {}
) {
    val manager by managerVM.uiState.collectAsStateWithLifecycle()

    var firstComposition by remember { mutableStateOf(true) }

    var stopwatch by remember { mutableStateOf(false) }
    var timeElapsed by remember { mutableIntStateOf(0) }

    val date = Calendar.getInstance().time
    val dateFormatter = SimpleDateFormat("dd MMM 'at' HH:mm", Locale.UK)


    LaunchedEffect(lifecycleOwner) {
        managerVM.startMonitoring()
    }

    LaunchedEffect(stopwatch) {
        if (stopwatch) {
            while (true) {
                delay(1.seconds)
                timeElapsed += 1
            }
        }
    }

    LaunchedEffect(manager.monitoringState) {
        if (manager.monitoringState == MonitoringStatus.Disconnected) {
            if (firstComposition) {
                firstComposition = false
            } else {
                navigateBack()
            }
        }

        if (manager.monitoringState == MonitoringStatus.Connected) {
            stopwatch = true
        } else if (manager.monitoringState == MonitoringStatus.Disconnecting) {
            stopwatch = false
        }
    }

    BackHandler {
        if (manager.monitoringState == MonitoringStatus.Connected) {
            managerVM.stopMonitoring()
        }
    }

    when (manager.monitoringState) {
        MonitoringStatus.Connecting -> {
            AlertDialog(title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) { Text("Connecting!") }
            }, onDismissRequest = {}, confirmButton = {})
        }

        MonitoringStatus.Disconnecting -> {
            AlertDialog(title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) { Text("Cleaning up!") }
            }, onDismissRequest = {}, confirmButton = {})
        }

        MonitoringStatus.Error -> {
            MonitoringErrorDialog {
                managerVM.dismissError()
            }
        }

        else -> {}
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { managerVM.stopMonitoring() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                title = {
                    Text(
                        dateFormatter.format(date),
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.headlineMedium
                    )
                },
            )
        }) { innerPadding ->

        Column(
            modifier = Modifier
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Text(
                    "ECG",
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.headlineMedium
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    "Heart rate",
                    modifier = Modifier.size(32.dp)
                )
                Text(
                    text = (manager.hr ?: "--").toString(),
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.displayLarge,
                )
                Box(modifier = Modifier.size(32.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        "Duration",
                        fontWeight = FontWeight.Medium,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = String.format(
                            Locale.UK,
                            "%02d:%02d:%02d",
                            timeElapsed / 3600,
                            (timeElapsed % 3600) / 60,
                            timeElapsed % 60
                        ),
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.headlineMedium
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        "Avg Hr",
                        fontWeight = FontWeight.Medium,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = (manager.avgHr ?: "--").toString(),
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.headlineMedium
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        "Max Hr",
                        fontWeight = FontWeight.Medium,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = (manager.maxHr ?: "--").toString(),
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.headlineMedium
                    )
                }

            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp),
                shape = CircleShape,
                onClick = {
                    managerVM.stopMonitoring()
                }
            ) {

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Square, "Stop square",
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        "Stop Recording",
                        fontWeight = FontWeight.Medium,
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }
        }
    }
}