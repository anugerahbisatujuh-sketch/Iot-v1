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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Troubleshoot
import androidx.compose.material.icons.outlined.TvOff
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.masgumai.iot.core.driver.DeviceDriver
import com.masgumai.iot.core.driver.DiscoveredDevice
import com.masgumai.iot.core.driver.PairingInput
import com.masgumai.iot.core.driver.UnsupportedDiscoveredDevice
import com.masgumai.iot.core.model.Room
import com.masgumai.iot.drivers.gree.GreeDriver
import com.masgumai.iot.drivers.gree.GreeUndecryptableHit
import com.masgumai.iot.drivers.onvif.OnvifCameraDriver
import com.masgumai.iot.drivers.onvif.RtspStreamCandidate
import com.masgumai.iot.ui.components.icon
import com.masgumai.iot.ui.theme.AmberGlow
import com.masgumai.iot.ui.theme.BluePrimary
import com.masgumai.iot.ui.theme.EmeraldOnline
import com.masgumai.iot.ui.viewmodel.AddDeviceUiState

@OptIn(ExperimentalMaterial3Api::class)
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
    onSelectRtspCandidate: (RtspStreamCandidate, PairingInput) -> Unit = { _, _ -> },
    onClearRtspCandidates: () -> Unit = {},
    onOpenGreeDiagnostics: () -> Unit = {},
    onNotify: (String) -> Unit = {},
    onDismissPairing: () -> Unit,
    onDismissUnavailable: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboardManager = LocalClipboardManager.current
    var showManualDialog by remember { mutableStateOf(false) }
    var manualSelectedDriver by remember(implementedDrivers) {
        mutableStateOf(implementedDrivers.firstOrNull())
    }

    // Pemindaian otomatis langsung berjalan saat layar dibuka
    LaunchedEffect(Unit) {
        if (!uiState.isScanning) {
            onStartScan()
        }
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
            rtspCandidates = uiState.rtspCandidates,
            onSelectRtspCandidate = onSelectRtspCandidate,
            onClearRtspCandidates = onClearRtspCandidates,
            onConfirm = onConfirmPair,
            onDismiss = onDismissPairing
        )
    }

    PullToRefreshBox(
        isRefreshing = uiState.isScanning,
        onRefresh = onStartScan,
        modifier = modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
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
                                Text(if (uiState.isScanning) "Hentikan" else "Pindai Ulang")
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

                        Spacer(modifier = Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = onOpenGreeDiagnostics,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("add_device_gree_diagnostics_button")
                        ) {
                            Icon(Icons.Outlined.Troubleshoot, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Diagnosa AC Gree")
                        }
                    }
                }
            }

            if (uiState.greeUndecryptableHits.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Respons AC Gree Perlu Pemeriksaan (${uiState.greeUndecryptableHits.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                items(uiState.greeUndecryptableHits, key = { "gree_unmatched_${it.ip}" }) { hit ->
                    GreeUndecryptableCard(
                        hit = hit,
                        onCopyReport = {
                            clipboardManager.setText(AnnotatedString(GreeDriver.formatUndecryptableReport(hit)))
                            onNotify("Laporan deteksi AC di ${hit.ip} disalin.")
                        },
                        onOpenDiagnostics = onOpenGreeDiagnostics
                    )
                }
            }

            if (uiState.discoveredDevices.isNotEmpty()) {
                item {
                    Text(
                        text = "Hasil Pemindaian (${uiState.discoveredDevices.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                }

                items(uiState.discoveredDevices, key = { "${it.driverId}_${it.address}" }) { device ->
                    DiscoveredDeviceCard(
                        device = device,
                        onPairClick = { onDiscoveredClick(device) }
                    )
                }
            }

            if (uiState.unsupportedTvs.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Ditemukan tapi belum didukung (${uiState.unsupportedTvs.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "TV merek lain terdeteksi di jaringan WiFi Anda dan sedang disiapkan pada pembaruan driver berikutnya.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                items(uiState.unsupportedTvs, key = { "${it.tempId}_${it.address}" }) { tv ->
                    UnsupportedTvCard(tv = tv)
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
}

@Composable
private fun GreeUndecryptableCard(
    hit: GreeUndecryptableHit,
    onCopyReport: () -> Unit,
    onOpenDiagnostics: () -> Unit
) {
    ElevatedCard(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gree_undecryptable_${hit.ip}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = AmberGlow,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AC ditemukan di ${hit.ip} tetapi protokolnya belum cocok",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Port 7000 merespons (${if (hit.hasTag) "ada field 'tag'" else "tanpa field 'tag'"}) • ${hit.errorSummary}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onCopyReport,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("copy_gree_unmatched_${hit.ip}")
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Salin laporan")
                }
                FilledTonalButton(
                    onClick = onOpenDiagnostics,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("diag_gree_unmatched_${hit.ip}")
                ) {
                    Icon(Icons.Outlined.Troubleshoot, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Diagnosa")
                }
            }
        }
    }
}

@Composable
private fun UnsupportedTvCard(
    tv: UnsupportedDiscoveredDevice
) {
    ElevatedCard(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(0.75f)
            .testTag("unsupported_tv_${tv.tempId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.TvOff,
                contentDescription = tv.brand,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(30.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tv.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${tv.brand} • ${tv.address}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = listOfNotNull(tv.modelInfo, tv.protocolHint).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = MaterialTheme.shapes.small,
                color = AmberGlow.copy(alpha = 0.16f)
            ) {
                Text(
                    text = "Belum didukung",
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberGlow,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
    val discoveryBadge = device.rawMetadata[OnvifCameraDriver.META_DISCOVERY_TYPE]
    ElevatedCard(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("discovered_device_${device.driverId}_${device.address}")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!discoveryBadge.isNullOrBlank()) {
                        val isOnvif = discoveryBadge.equals("ONVIF", ignoreCase = true)
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (isOnvif) {
                                EmeraldOnline.copy(alpha = 0.16f)
                            } else {
                                BluePrimary.copy(alpha = 0.14f)
                            }
                        ) {
                            Text(
                                text = discoveryBadge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isOnvif) EmeraldOnline else BluePrimary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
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
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("pair_discovered_${device.address}")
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
    rtspCandidates: List<RtspStreamCandidate>,
    onSelectRtspCandidate: (RtspStreamCandidate, PairingInput) -> Unit,
    onClearRtspCandidates: () -> Unit,
    onConfirm: (PairingInput) -> Unit,
    onDismiss: () -> Unit
) {
    var customName by remember(target.tempId) { mutableStateOf(target.name) }
    var aliasesText by remember(target.tempId) { mutableStateOf("") }
    var selectedRoomId by remember(target.tempId) { mutableStateOf(rooms.firstOrNull()?.id) }
    val fieldValues = remember(target.tempId) {
        mutableStateMapOf<String, String>().apply {
            target.macAddress?.let { put("mac", it) }
            target.requiresPairingInput.forEach { field ->
                if (field.defaultValue.isNotBlank() && !containsKey(field.key)) {
                    put(field.key, field.defaultValue)
                }
            }
        }
    }
    val secretVisibility = remember(target.tempId) { mutableStateMapOf<String, Boolean>() }

    fun buildCurrentInput(): PairingInput {
        val aliases = aliasesText.split(",").map { it.trim() }.filter { it.isNotBlank() }
        return PairingInput(
            values = fieldValues.toMap(),
            customName = customName,
            roomId = selectedRoomId,
            aliases = aliases
        )
    }

    AlertDialog(
        onDismissRequest = { if (!isPairing) onDismiss() },
        title = { Text("Pairing ${driver?.displayName ?: target.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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

                if (rtspCandidates.isNotEmpty()) {
                    Text(
                        text = "Pilih Stream RTSP yang Berhasil Diuji:",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    rtspCandidates.forEachIndexed { idx, candidate ->
                        Surface(
                            onClick = { onSelectRtspCandidate(candidate, buildCurrentInput()) },
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("rtsp_candidate_$idx")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = EmeraldOnline
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = candidate.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = candidate.sanitizedUrl,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    TextButton(onClick = onClearRtspCandidates) {
                        Text("Ubah Username / Password")
                    }
                } else {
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
                        placeholder = { Text("Contoh: kamera depan, cctv teras") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    target.requiresPairingInput.forEach { field ->
                        val isRevealed = secretVisibility[field.key] == true
                        OutlinedTextField(
                            value = fieldValues[field.key].orEmpty(),
                            onValueChange = { fieldValues[field.key] = it },
                            label = { Text(field.label) },
                            placeholder = { Text(field.hint) },
                            singleLine = true,
                            visualTransformation = if (field.isSecret && !isRevealed) {
                                PasswordVisualTransformation()
                            } else {
                                VisualTransformation.None
                            },
                            trailingIcon = if (field.isSecret) {
                                {
                                    IconButton(
                                        onClick = { secretVisibility[field.key] = !isRevealed },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = if (isRevealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                            contentDescription = if (isRevealed) "Sembunyikan sandi" else "Tampilkan sandi"
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pairing_field_${field.key}")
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
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = errorText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (rtspCandidates.isEmpty()) {
                Button(
                    onClick = { onConfirm(buildCurrentInput()) },
                    enabled = !isPairing,
                    modifier = Modifier.testTag("confirm_pair_button")
                ) {
                    Text("Pasang Perangkat")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isPairing) {
                Text("Batal")
            }
        }
    )
}
