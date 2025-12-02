package dev.jstock.hrm.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.jstock.hrm.bluetooth_view_models.DeviceScannerVM
import dev.jstock.hrm.bluetooth_view_models.BluetoothManagerVM

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Devices(
    lifecycleOwner: LifecycleOwner = LocalLifecycleOwner.current,
    scannerVM: DeviceScannerVM = viewModel(factory = DeviceScannerVM.Factory),
    managerVM: BluetoothManagerVM = viewModel(factory = BluetoothManagerVM.Factory),
    navigateBack: () -> Unit
) {
    val foundDevices by scannerVM.uiState.collectAsStateWithLifecycle()
    val manager by managerVM.uiState.collectAsStateWithLifecycle()

    DisposableEffect(lifecycleOwner) {
        scannerVM.startScanning()

        onDispose {
            scannerVM.stopScanning()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = navigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                title = {
                    Text(
                        "Devices",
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
                    .fillMaxWidth(),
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
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            modifier = Modifier.padding(end = 16.dp),
                            imageVector = Icons.Rounded.Devices,
                            contentDescription = "Back",
                        )
                        Column {
                            Text(manager.selectedDevice?.first ?: "No heart rate monitor selected", style = MaterialTheme.typography.titleMedium)
                            Text(manager.selectedDevice?.second ?: "Please select a device from the list below")
                        }
                    }

                }
            }

            Text(
                "Found devices",
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.headlineMedium
            )

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(foundDevices) { device ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        onClick = {
                            managerVM.setSelectedDevice(device)
                            navigateBack()
                        }
                    ) {
                        Column(
                            verticalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .height(80.dp)
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    modifier = Modifier.padding(end = 16.dp),
                                    imageVector = Icons.Rounded.Wifi,
                                    contentDescription = "Back",
                                )
                                Column {
                                    Text(
                                        device.first,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(device.second)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
