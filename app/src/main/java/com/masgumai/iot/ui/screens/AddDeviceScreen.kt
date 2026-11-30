package com.masgumai.iot.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.masgumai.iot.core.driver.DeviceDriver
import com.masgumai.iot.core.driver.DiscoveredDevice
import com.masgumai.iot.core.driver.PairingInput
import com.masgumai.iot.core.model.Room
import com.masgumai.iot.ui.components.icon
import com.masgumai.iot.ui.theme.AmberGlow
import com.masgumai.iot.ui.theme.EmeraldOnline
import com.masgumai.iot.ui.viewmodel.AddDeviceUiState

@Composable
fun AddDeviceScreen(
    uiState: AddDeviceUiState,
    allDrivers: List<DeviceDriver>,
    implementedDrivers: List<DeviceDriver>,
    rooms: List<Room>,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onDiscoveredClick: (DiscoveredDevice) -> Unit,
    onOpenManualPairing: (DeviceDriver, String, Map<String, String>) -> Unit,
    onDriverCardClick: (DeviceDriver, (DeviceDriver) -> Unit) -> Unit,
    onConfirmPair: (PairingInput) -> Unit,
    onDismissPairing: () -> Unit,
    onDismissUnavailable: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showManualDialog by remember { mutableStateOf(false) }
    var manualSelectedDriver by remember(implementedDrivers) {
        mutableStateOf(implementedDrivers.firstOrNull())
    }

    if (uiState.unavailableStubMessage != null) {
        AlertDialog(
            onDismissRequest = onDismissUnavailable,
            title = { Text("Belum Tersedia") },
            text = { Text(uiState.unavailableStubMessage) },
            confirmButton = {
                TextButton(onClick = onDismissUnavailable) {
                    Text("Mengerti")
                }
            }
        )
    }

    if (showManualDialog && manualSelectedDriver != null) {
        ManualIpDialog(
            drivers = implementedDrivers,
            initialDriver = manualSelectedDriver!!,
            onConnect = { driver, ip, mac ->
                showManualDialog = false
                onOpenManualPairing(driver, ip, if (mac.isNotBlank()) mapOf("mac" to mac) else emptyMap())
            },
            onDismiss = { showManualDialog = false }
        )
    }

    uiState.pairingTarget?.let { target ->
        val driver = allDrivers.firstOrNull { it.id == target.driverId }
        PairingConfirmDialog(
            target = target,
            driver = driver,
            rooms = rooms,
            isPairing = uiState.isPairing,
            errorText = uiState.pairingError,
            onConfirm = onConfirmPair,
            onDismiss = onDismissPairing
        )
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Image(
                            painter = painterResource(id = R.drawable.img_scan_devices),
                            contentDescription = "Ilustrasi pemindaian perangkat WiFi lokal",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(MaterialTheme.shapes.medium)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Pindai Perangkat WiFi Lokal",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = uiState.scanStatusText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.isScanning) {
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = { if (uiState.isScanning) onStopScan() else onStartScan() },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("scan_devices_button")
                            ) {
                                Icon(
                                    imageVector = if (uiState.isScanning) Icons.Outlined.Stop else Icons.Outlined.Radar,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (uiState.isScanning) "Hentikan" else "Pindai Paralel")
                            }

                            OutlinedButton(
                                onClick = { showManualDialog = true },
                                enabled = implementedDrivers.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("manual_ip_button")
                            ) {
                                Icon(Icons.Outlined.Lan, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("IP Manual")
                            }
                        }
                    }
                }
            }

            if (uiState.discoveredDevices.isNotEmpty()) {
                item {
                    Text(
                        text = "Hasil Pemindaian (${uiState.discoveredDevices.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                }

                items(uiState.discoveredDevices, key = { "${it.tempId}_${it.address}" }) { device ->
                    DiscoveredDeviceCard(
                        device = device,
                        onPairClick = { onDiscoveredClick(device) }
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Katalog Driver Terdaftar (${allDrivers.size})",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "Driver aktif dapat ditambah via IP manual; driver bertanda \"Segera hadir\" adalah kerangka siap kembang.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            items(allDrivers, key = { it.id }) { driver ->
                DriverCatalogCard(
                    driver = driver,
                    onClick = {
                        onDriverCardClick(driver) { activeDriver ->
                            manualSelectedDriver = activeDriver
                            showManualDialog = true
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun DiscoveredDeviceCard(
    device: DiscoveredDevice,
    onPairClick: () -> Unit
) {
    ElevatedCard(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = device.type.icon(),
                contentDescription = device.type.labelId,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(device.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${device.address}${device.macAddress?.let { " • $it" }.orEmpty()}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                device.modelInfo?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            FilledTonalButton(
                onClick = onPairClick,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Pairing")
            }
        }
    }
}

@Composable
private fun DriverCatalogCard(
    driver: DeviceDriver,
    onClick: () -> Unit
) {
    ElevatedCard(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("driver_catalog_${driver.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = driver.supportedTypes.firstOrNull()?.icon() ?: Icons.Outlined.Devices,
                contentDescription = null,
                tint = if (driver.isImplemented) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = driver.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (driver.isImplemented) {
                            EmeraldOnline.copy(alpha = 0.16f)
                        } else {
                            AmberGlow.copy(alpha = 0.16f)
                        }
                    ) {
                        Text(
                            text = if (driver.isImplemented) "Aktif" else "Segera hadir",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (driver.isImplemented) EmeraldOnline else AmberGlow,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = driver.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManualIpDialog(
    drivers: List<DeviceDriver>,
    initialDriver: DeviceDriver,
    onConnect: (DeviceDriver, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedDriver by remember { mutableStateOf(initialDriver) }
    var ipAddress by remember { mutableStateOf("") }
    var macAddress by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Perangkat via IP Manual") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Pilih Driver Perangkat", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    drivers.forEach { driver ->
                        FilterChip(
                            selected = selectedDriver.id == driver.id,
                            onClick = { selectedDriver = driver },
                            label = { Text(driver.displayName) }
                        )
                    }
                }
                OutlinedTextField(
                    value = ipAddress,
                    onValueChange = { ipAddress = it },
                    label = { Text("Alamat IP Lokal") },
                    placeholder = { Text("Contoh: 192.168.1.50") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = macAddress,
                    onValueChange = { macAddress = it },
                    label = { Text("Alamat MAC (Opsional, wajib untuk WOL TV)") },
                    placeholder = { Text("AA:BB:CC:DD:EE:FF") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                selectedDriver.pairingHint?.let { hint ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConnect(selectedDriver, ipAddress, macAddress) },
                enabled = ipAddress.isNotBlank()
            ) {
                Text("Lanjut Pairing")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PairingConfirmDialog(
    target: DiscoveredDevice,
    driver: DeviceDriver?,
    rooms: List<Room>,
    isPairing: Boolean,
    errorText: String?,
    onConfirm: (PairingInput) -> Unit,
    onDismiss: () -> Unit
) {
    var customName by remember(target.tempId) { mutableStateOf(target.name) }
    var aliasesText by remember(target.tempId) { mutableStateOf("") }
    var selectedRoomId by remember(target.tempId) { mutableStateOf(rooms.firstOrNull()?.id) }
    val fieldValues = remember(target.tempId) {
        mutableStateMapOf<String, String>().apply {
            target.macAddress?.let { put("mac", it) }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isPairing) onDismiss() },
        title = { Text("Pairing ${driver?.displayName ?: target.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AssistChip(
                    onClick = {},
                    label = { Text("Alamat: ${target.address}") }
                )

                driver?.pairingHint?.let { hint ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                    ) {
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    label = { Text("Nama Perangkat") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = aliasesText,
                    onValueChange = { aliasesText = it },
                    label = { Text("Alias Suara (opsional, pisahkan koma)") },
                    placeholder = { Text("Contoh: AC kamar, pendingin utama") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                target.requiresPairingInput.forEach { field ->
                    OutlinedTextField(
                        value = fieldValues[field.key].orEmpty(),
                        onValueChange = { fieldValues[field.key] = it },
                        label = { Text(field.label) },
                        placeholder = { Text(field.hint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (rooms.isNotEmpty()) {
                    Text("Ruangan", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rooms.forEach { room ->
                            FilterChip(
                                selected = selectedRoomId == room.id,
                                onClick = { selectedRoomId = room.id },
                                label = { Text(room.name) }
                            )
                        }
                    }
                }

                if (isPairing) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        Text("Menghubungkan & melakukan pairing lokal...")
                    }
                }

                if (!errorText.isNullOrBlank()) {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val aliases = aliasesText.split(",").map { it.trim() }.filter { it.isNotBlank() }
                    onConfirm(
                        PairingInput(
                            values = fieldValues.toMap(),
                            customName = customName,
                            roomId = selectedRoomId,
                            aliases = aliases
                        )
                    )
                },
                enabled = !isPairing
            ) {
                Text("Pasang Perangkat")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isPairing) {
                Text("Batal")
            }
        }
    )
}
