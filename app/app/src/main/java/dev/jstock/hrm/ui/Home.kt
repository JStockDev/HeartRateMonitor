package dev.jstock.hrm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Circle
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.jstock.hrm.connectivity.BluetoothServiceManagerVM
import dev.jstock.hrm.database.HrDatabase
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toJavaLocalDateTime
import kotlinx.datetime.toLocalDateTime
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Home(
    managerVM: BluetoothServiceManagerVM = viewModel(),
    navigateToSettings: () -> Unit,
    navigateToRecord: () -> Unit
) {
    val manager by managerVM.uiState.collectAsStateWithLifecycle()
    val hrSessionDao = HrDatabase.get(LocalContext.current).hrSessionDao()

    val sessions by hrSessionDao.getAllFlow().collectAsStateWithLifecycle(listOf())

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Hr Monitor",
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.headlineMedium
                    )
                },
                actions = {
                    IconButton(onClick = navigateToSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "ECG",
                        )
                    }

                }
            )
        },
        floatingActionButtonPosition = FabPosition.Center,
        floatingActionButton = {
            LargeFloatingActionButton(onClick = navigateToRecord, shape = CircleShape, containerColor = MaterialTheme.colorScheme.errorContainer) {
                Icon(
                    imageVector = Icons.Rounded.Circle,
                    contentDescription = "ECG",
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }

    ) { innerPadding ->

        LazyColumn(
            modifier = Modifier
                .padding(innerPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(sessions) { session ->
                val dateFormatter = SimpleDateFormat("dd MMM 'at' HH:mm", Locale.UK)
                val date = dateFormatter.format(
                    Date.from(
                        java.time.Instant.ofEpochSecond(
                            session.startDate.epochSeconds,
                            session.startDate.nanosecondsOfSecond.toLong()
                        )
                    )
                )

                val hr = mutableListOf<Int>()

                for (point in session.data) {
                    if (point.heartRate != null) {
                        hr.add(point.heartRate)
                    }
                }

                val maxHr = hr.max()
                val avgHr = hr.sum() / hr.size

                val duration = (session.endDate - session.startDate).inWholeSeconds

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(16.dp),
                    onClick = {}
                ) {
                    Column(
                        verticalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .height(80.dp)
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = date,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Medium,
                            )

                            Text(
                                "Avg: $avgHr bpm",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Normal
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = String.format(
                                    Locale.UK,
                                    "%02d:%02d:%02d",
                                    duration / 3600,
                                    (duration % 3600) / 60,
                                    duration % 60
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Normal,
                            )
                            Text(
                                "Max: $maxHr bpm",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Normal,
                                modifier = Modifier.padding(0.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}