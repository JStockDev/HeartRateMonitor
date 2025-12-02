package dev.jstock.hrm.ui

import android.icu.util.Calendar
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.jstock.hrm.bluetooth_view_models.BluetoothManagerVM
import dev.jstock.hrm.bluetooth_view_models.MonitoringStatus
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.text.format
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Preview(device = "id:pixel_8_pro")
fun Record(
    lifecycleOwner: LifecycleOwner = LocalLifecycleOwner.current,
    managerVM: BluetoothManagerVM = viewModel(factory = BluetoothManagerVM.Factory),
    navigateBack: () -> Unit = {}
) {
    val manager by managerVM.uiState.collectAsStateWithLifecycle()

    var firstComposition by remember { mutableStateOf(true) }

    var stopwatch by remember { mutableStateOf(false) }
    var timeElapsed by remember { mutableIntStateOf(0) }

    val displaySize = 70
    val ecgPoints = remember { mutableStateListOf<Double>() }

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

    LaunchedEffect(manager.heartRateData?.ecg) {

        if (manager.heartRateData != null) {
            for (point in manager.heartRateData!!.ecg) {
                if (ecgPoints.size > displaySize) {
                    val rangeToRemove = ecgPoints.size - displaySize

                    ecgPoints.removeRange(0, rangeToRemove)
                }
                ecgPoints.add(point.ecg)

                delay(2.milliseconds)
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

        is MonitoringStatus.Error -> {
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
                val lineColour = MaterialTheme.colorScheme.onSurfaceVariant

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {

                    val middle = size.height / 2
                    val maxEcg = 2.5
                    val factor = middle / maxEcg

                    val gap = size.width / displaySize.toFloat()
                    var pointX = 0f

                    val path = Path()

                    for (point in ecgPoints) {
                        val pointY = middle + ((-point) * factor).toFloat()

                        if (pointX == 0f) {
                            path.moveTo(pointX, pointY)
                        } else {
                            path.lineTo(pointX, pointY)
                        }

                        pointX += gap
                    }

                    drawPath(
                        path = path,
                        color = lineColour,
                        style = Stroke(width = 30f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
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
                    modifier = Modifier
                        .size(32.dp)
                        .padding(end = 4.dp)
                )
                Text(
                    text = (manager.heartRateData?.hr?.hr ?: "--").toString(),
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.displayLarge,
                )
                Box(modifier = Modifier
                    .size(32.dp)
                    .padding(start = 4.dp))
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
                        text = (manager.heartRateData?.hr?.avgHr ?: "--").toString(),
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
                        text = (manager.heartRateData?.hr?.maxHr ?: "--").toString(),
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.headlineMedium
                    )
                }

            }

            Card(
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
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
                        modifier = Modifier
                            .size(16.dp)
                            .padding(end = 4.dp),
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        "Stop Recording",
                        fontWeight = FontWeight.Medium,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }
}