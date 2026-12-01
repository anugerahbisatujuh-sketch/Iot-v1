package com.masgumai.iot.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SettingsRemote
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Troubleshoot
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.masgumai.iot.core.model.Capability
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.DeviceType
import com.masgumai.iot.core.model.Scene
import com.masgumai.iot.core.system.PhoneCapabilitiesSnapshot
import com.masgumai.iot.data.preferences.VoiceControlMode
import com.masgumai.iot.drivers.gree.GreeDriver
import com.masgumai.iot.drivers.gree.GreeProtocolMode
import com.masgumai.iot.drivers.gree.GreeProtocolVersion
import com.masgumai.iot.ui.components.AddDeviceDashedTileCard
import com.masgumai.iot.ui.components.DeviceIllustrationIcon
import com.masgumai.iot.ui.components.EditDeviceDialog
import com.masgumai.iot.ui.components.HomeDeviceTileCard
import com.masgumai.iot.ui.components.MasGumLogo
import com.masgumai.iot.ui.components.MasGumMascot
import com.masgumai.iot.ui.components.MicrophoneRationaleDialog
import com.masgumai.iot.ui.components.RenderCapabilityControl
import com.masgumai.iot.ui.components.VoiceCommandBottomSheet
import com.masgumai.iot.ui.theme.AmberWarning
import com.masgumai.iot.ui.theme.AmberWarningContainer
import com.masgumai.iot.ui.theme.BluePrimary
import com.masgumai.iot.ui.theme.BluePrimaryDark
import com.masgumai.iot.ui.theme.BlueSkyAccent
import com.masgumai.iot.ui.theme.GreenOn
import com.masgumai.iot.ui.theme.GreenOnContainer
import com.masgumai.iot.ui.theme.RedError
import com.masgumai.iot.ui.viewmodel.HomeUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    capabilitiesSnapshot: PhoneCapabilitiesSnapshot,
    onSelectRoom: (String?) -> Unit,
    onDeviceCommand: (Device, Command) -> Unit,
    onTriggerScene: (Scene) -> Unit,
    onUpdateDevice: (Device, String, String?, String, String?) -> Unit,
    onDeleteDevice: (Device) -> Unit,
    onOpenVoiceSheet: (Boolean) -> Unit,
    onDismissVoiceSheet: () -> Unit,
    onStartVoiceListening: () -> Unit,
    onStopVoiceListening: () -> Unit,
    onSubmitTextVoiceCommand: (String) -> Unit,
    onRefreshCapabilities: () -> Unit,
    onOpenAddDevice: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenVoiceSettings: () -> Unit = {},
    onActivate24hVoice: () -> Unit = {},
    onSwitchToManualVoice: () -> Unit = {},
    onPauseVoice24h: (Int) -> Unit = {},
    onResumeVoice24h: () -> Unit = {},
    onOpenRemote: (Device) -> Unit,
    onOpenLiveView: (Device) -> Unit = {},
    onUpdateGreeProtocolMode: (Device, GreeProtocolMode) -> Unit = { _, _ -> },
    onOpenGreeDiagnostics: () -> Unit = {},
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var detailDeviceId by remember { mutableStateOf<String?>(null) }
    var longPressDevice by remember { mutableStateOf<Device?>(null) }
    var editingDevice by remember { mutableStateOf<Device?>(null) }
    var deletingDevice by remember { mutableStateOf<Device?>(null) }
    var showMicRationale by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshCapabilities()
        if (granted) {
            onOpenVoiceSheet(true)
        } else {
            onNotify("Izin mikrofon ditolak. Anda tetap dapat mengetik perintah di lembar suara atau memakai kontrol layar.")
            onOpenVoiceSheet(false)
        }
    }

    val voice24hPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        onRefreshCapabilities()
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true || capabilitiesSnapshot.hasRecordAudioPermission
        if (micGranted) {
            onActivate24hVoice()
        } else {
            onNotify("Izin mikrofon diperlukan untuk mengaktifkan Mode Suara 24 Jam.")
        }
    }

    val detailDevice = remember(detailDeviceId, uiState.activeDevices) {
        detailDeviceId?.let { id -> uiState.activeDevices.firstOrNull { it.id == id } }
    }
    val roomMap = remember(uiState.rooms) { uiState.rooms.associateBy { it.id } }

    val voiceHardwareSupported =
        capabilitiesSnapshot.hasMicrophoneHardware && capabilitiesSnapshot.isSpeechRecognizerAvailable

    // Dialog ubah nama / ruangan / alias / MAC
    editingDevice?.let { device ->
        EditDeviceDialog(
            device = device,
            rooms = uiState.rooms,
            onSave = { newName, roomId, aliasesCsv, mac ->
                onUpdateDevice(device, newName, roomId, aliasesCsv, mac)
                editingDevice = null
            },
            onDismiss = { editingDevice = null }
        )
    }

    // Dialog konfirmasi hapus perangkat
    deletingDevice?.let { device ->
        AlertDialog(
            onDismissRequest = { deletingDevice = null },
            title = { Text("Hapus Perangkat?") },
            text = { Text("Perangkat \"${device.name}\" akan dihapus dari daftar rumah lokal Anda.") },
            confirmButton = {
                Button(
                    onClick = {
                        if (detailDeviceId == device.id) detailDeviceId = null
                        onDeleteDevice(device)
                        deletingDevice = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RedError)
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { deletingDevice = null }) { Text("Batal") }
            }
        )
    }

    // Menu aksi tekan lama pada kartu perangkat
    longPressDevice?.let { device ->
        AlertDialog(
            onDismissRequest = { longPressDevice = null },
            title = { Text(device.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${device.type.labelId} • ${device.address}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            longPressDevice = null
                            editingDevice = device
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ubah Nama, Ruangan & Alias")
                    }
                    OutlinedButton(
                        onClick = {
                            longPressDevice = null
                            deletingDevice = device
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RedError),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Hapus Perangkat")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { longPressDevice = null }) { Text("Tutup") }
            }
        )
    }

    if (showMicRationale) {
        MicrophoneRationaleDialog(
            onGrantClick = {
                showMicRationale = false
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            onDismiss = { showMicRationale = false }
        )
    }

    // Bottom sheet detail perangkat (kontrol capability lengkap)
    if (detailDevice != null) {
        val detailSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val isBusy = detailDevice.id in uiState.busyDeviceIds
        ModalBottomSheet(
            onDismissRequest = { detailDeviceId = null },
            sheetState = detailSheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DeviceIllustrationIcon(
                        type = detailDevice.type,
                        isOn = detailDevice.state.isOn == true && detailDevice.state.isOnline,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = detailDevice.name,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        val roomLabel = roomMap[detailDevice.roomId]?.name
                        Text(
                            text = listOfNotNull(roomLabel, detailDevice.address).joinToString(" • "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (detailDevice.metadata["demo"] != "true") {
                        IconButton(
                            onClick = { onDeviceCommand(detailDevice, Command.RefreshState) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Perbarui status perangkat")
                        }
                    }
                }

                if (isBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (detailDevice.metadata["demo"] == "true") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BluePrimary.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Mode Demo aktif: perubahan kontrol pada kartu ini hanya simulasi lokal tanpa akses jaringan.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = BluePrimary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                detailDevice.metadata["wol_hint"]?.let { hint ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (detailDevice.macAddress.isNullOrBlank()) {
                                "Wake-on-LAN: $hint. Atur alamat MAC dengan tekan lama kartu."
                            } else {
                                "Wake-on-LAN siap (${detailDevice.macAddress}) • $hint"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                val supportsRemoteDetail = detailDevice.type == DeviceType.TV ||
                    detailDevice.capabilities.any { it is Capability.RemoteKeys || it is Capability.Touchpad }
                if (supportsRemoteDetail) {
                    Button(
                        onClick = {
                            val target = detailDevice
                            detailDeviceId = null
                            onOpenRemote(target)
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("detail_open_remote_${detailDevice.id}")
                    ) {
                        Icon(Icons.Outlined.SettingsRemote, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Buka Remote TV Lengkap", fontWeight = FontWeight.Bold)
                    }
                }

                if (detailDevice.type == DeviceType.CAMERA) {
                    Button(
                        onClick = {
                            val target = detailDevice
                            detailDeviceId = null
                            onOpenLiveView(target)
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("detail_open_live_view_${detailDevice.id}")
                    ) {
                        Icon(Icons.Outlined.Videocam, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Buka Live View CCTV", fontWeight = FontWeight.Bold)
                    }
                }

                detailDevice.capabilities.forEach { capability ->
                    RenderCapabilityControl(
                        deviceId = detailDevice.id,
                        capability = capability,
                        state = detailDevice.state,
                        onCommand = { cmd -> onDeviceCommand(detailDevice, cmd) }
                    )
                }

                if (detailDevice.driverId == GreeDriver.DRIVER_ID) {
                    val selectedMode = GreeProtocolMode.fromId(detailDevice.metadata[GreeDriver.META_PROTOCOL_MODE])
                    val detectedVer = GreeProtocolVersion.fromMetadata(detailDevice.metadata[GreeDriver.META_PROTOCOL])
                    val firmwareVer = detailDevice.metadata[GreeDriver.META_FIRMWARE_VER]

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gree_advanced_section")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Lanjutan — Protokol AC Gree",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = buildString {
                                    append("Terdeteksi: ${detectedVer?.displayLabel ?: "Auto"}")
                                    if (!firmwareVer.isNullOrBlank()) append(" • ver $firmwareVer")
                                    if (!detailDevice.macAddress.isNullOrBlank()) append(" • MAC ${detailDevice.macAddress}")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                GreeProtocolMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = selectedMode == mode,
                                        onClick = { onUpdateGreeProtocolMode(detailDevice, mode) },
                                        label = { Text(mode.labelId) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("gree_protocol_${mode.id}")
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    detailDeviceId = null
                                    onOpenGreeDiagnostics()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("gree_detail_open_diagnostics")
                            ) {
                                Icon(Icons.Outlined.Troubleshoot, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Diagnosa AC Gree")
                            }
                        }
                    }
                }
            }
        }
    }

    // Bottom sheet perintah suara (animasi gelombang + gelembung transkrip + hasil majemuk)
    if (uiState.voiceSheet.isVisible) {
        VoiceCommandBottomSheet(
            sheetStateData = uiState.voiceSheet,
            speechState = uiState.speechState,
            voiceSupported = voiceHardwareSupported,
            hasMicPermission = capabilitiesSnapshot.hasRecordAudioPermission,
            onStartListening = onStartVoiceListening,
            onStopListening = onStopVoiceListening,
            onRequestMicPermission = { showMicRationale = true },
            onSubmitTextCommand = onSubmitTextVoiceCommand,
            onDismiss = onDismissVoiceSheet
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Latar gradasi biru bagian atas yang memudar ke latar terang
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            BluePrimaryDark,
                            BluePrimary,
                            BluePrimary.copy(alpha = 0.65f),
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
        )

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val columnCount = when {
                maxWidth >= 840.dp -> 4
                maxWidth >= 600.dp -> 3
                else -> 2
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(columnCount),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // 1. Header gradasi biru: Kiri logo + "IoT by MasGum.Ai", Kanan ikon gear
                item(span = { GridItemSpan(columnCount) }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MasGumLogo(onDarkHeader = true, iconSize = 40.dp)

                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.18f)
                        ) {
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("home_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = "Buka Pengaturan",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }

                // 2. Banner status rumah dinamis (tidak pernah menampilkan Aman jika belum terverifikasi)
                item(span = { GridItemSpan(columnCount) }) {
                    HomeDynamicStatusBanner(devices = uiState.activeDevices)
                }

                // 2b. Chip status mode kendali suara (di bawah banner): "Mode Manual" atau "Mendengarkan 'Halo MasGum'"
                item(span = { GridItemSpan(columnCount) }) {
                    HomeVoiceModeChipRow(
                        preferences = uiState.preferences,
                        onToggleMode = {
                            if (uiState.preferences.voiceControlMode == VoiceControlMode.ALWAYS_ON_24H) {
                                onSwitchToManualVoice()
                            } else {
                                val perms = buildList {
                                    add(Manifest.permission.RECORD_AUDIO)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        add(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                                voice24hPermissionLauncher.launch(perms.toTypedArray())
                            }
                        },
                        onPause15m = { onPauseVoice24h(15) },
                        onPause1h = { onPauseVoice24h(60) },
                        onResume = onResumeVoice24h,
                        onOpenVoiceSettings = onOpenVoiceSettings
                    )
                }

                // Penanda Mode Demo jika aktif
                if (uiState.preferences.isDemoMode) {
                    item(span = { GridItemSpan(columnCount) }) {
                        AssistChip(
                            onClick = {},
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Science,
                                    contentDescription = null,
                                    tint = BluePrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "Mode Demo Aktif (8 perangkat contoh tanpa jaringan)",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        )
                    }
                }

                // Scene cepat (jika sudah ada scene)
                if (uiState.scenes.isNotEmpty()) {
                    item(span = { GridItemSpan(columnCount) }) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(uiState.scenes, key = { it.id }) { scene ->
                                Surface(
                                    onClick = { onTriggerScene(scene) },
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 1.dp,
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("home_scene_${scene.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AutoAwesome,
                                            contentDescription = null,
                                            tint = BluePrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = scene.name,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Filter ruangan
                if (uiState.activeDevices.isNotEmpty() && uiState.rooms.isNotEmpty()) {
                    item(span = { GridItemSpan(columnCount) }) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = uiState.selectedRoomId == null,
                                    onClick = { onSelectRoom(null) },
                                    label = { Text("Semua (${uiState.activeDevices.size})") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = BluePrimary,
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                            }
                            items(uiState.rooms, key = { it.id }) { room ->
                                val count = uiState.activeDevices.count { it.roomId == room.id }
                                FilterChip(
                                    selected = uiState.selectedRoomId == room.id,
                                    onClick = { onSelectRoom(room.id) },
                                    label = { Text("${room.name} ($count)") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = BluePrimary,
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                            }
                        }
                    }
                }

                // 3. Isi grid: Empty state maskot jika belum ada perangkat, atau grid kartu perangkat
                if (uiState.activeDevices.isEmpty()) {
                    item(span = { GridItemSpan(columnCount) }) {
                        HomeEmptyMascotState(onAddDevice = onOpenAddDevice)
                    }
                } else {
                    items(uiState.filteredDevices, key = { it.id }) { device ->
                        val supportsRemote = device.type == DeviceType.TV ||
                            device.capabilities.any { it is Capability.RemoteKeys || it is Capability.Touchpad }
                        HomeDeviceTileCard(
                            device = device,
                            onCardClick = { detailDeviceId = device.id },
                            onCardLongPress = { longPressDevice = device },
                            onQuickAction = { cmd -> onDeviceCommand(device, cmd) },
                            onOpenRemote = if (supportsRemote) {
                                { onOpenRemote(device) }
                            } else {
                                null
                            },
                            onOpenLiveView = if (device.type == DeviceType.CAMERA) {
                                { onOpenLiveView(device) }
                            } else {
                                null
                            }
                        )
                    }

                    // 4. Kartu terakhir "+ Tambah Perangkat" (garis putus-putus)
                    item(key = "add_device_tile") {
                        AddDeviceDashedTileCard(onClick = onOpenAddDevice)
                    }
                }
            }
        }

        // 5. Tombol mikrofon: FAB bulat gradasi biru di kanan bawah di atas navigasi
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 18.dp)
        ) {
            Surface(
                onClick = {
                    when {
                        !voiceHardwareSupported -> onOpenVoiceSheet(false)
                        !capabilitiesSnapshot.hasRecordAudioPermission -> showMicRationale = true
                        else -> onOpenVoiceSheet(true)
                    }
                },
                shape = CircleShape,
                shadowElevation = 8.dp,
                color = Color.Transparent,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(64.dp)
                    .testTag("voice_mic_fab")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(BlueSkyAccent, BluePrimary, BluePrimaryDark)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Mic,
                        contentDescription = "Perintah Suara",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
    }
}

private data class StatusBannerModel(
    val title: String,
    val subtitle: String,
    val accentColor: Color,
    val containerColor: Color,
    val leftIcon: ImageVector,
    val rightIcon: ImageVector
)

@Composable
private fun HomeDynamicStatusBanner(devices: List<Device>) {
    val offlineCount = devices.count { !it.state.isOnline }
    val hasOpenEntry = devices.any { device ->
        (device.type == DeviceType.GATE && device.state.isOpen == true) ||
            (device.type == DeviceType.DOOR_LOCK && device.state.isLocked == false)
    }

    val model = when {
        devices.isEmpty() -> StatusBannerModel(
            title = "Belum ada perangkat",
            subtitle = "Tambahkan perangkat WiFi lokal untuk mulai memantau rumah",
            accentColor = BluePrimary,
            containerColor = BluePrimary.copy(alpha = 0.14f),
            leftIcon = Icons.Filled.Home,
            rightIcon = Icons.Outlined.Info
        )
        offlineCount > 0 -> StatusBannerModel(
            title = "$offlineCount perangkat tidak terhubung",
            subtitle = "Periksa WiFi lokal atau sumber daya perangkat Anda",
            accentColor = AmberWarning,
            containerColor = AmberWarningContainer,
            leftIcon = Icons.Filled.Home,
            rightIcon = Icons.Outlined.WarningAmber
        )
        hasOpenEntry -> StatusBannerModel(
            title = "Perhatian Keamanan",
            subtitle = "Ada gerbang atau kunci pintu yang berstatus terbuka",
            accentColor = AmberWarning,
            containerColor = AmberWarningContainer,
            leftIcon = Icons.Filled.Home,
            rightIcon = Icons.Outlined.WarningAmber
        )
        else -> StatusBannerModel(
            title = "Rumah Anda Aman",
            subtitle = "Semua perangkat terhubung",
            accentColor = GreenOn,
            containerColor = GreenOnContainer,
            leftIcon = Icons.Filled.Home,
            rightIcon = Icons.Filled.CheckCircle
        )
    }

    val shape = RoundedCornerShape(20.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .shadow(elevation = 8.dp, shape = shape, ambientColor = Color(0x1F0B2A5B), spotColor = Color(0x1F0B2A5B))
            .testTag("home_status_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(model.accentColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = model.leftIcon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = model.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = model.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = model.rightIcon,
                contentDescription = model.title,
                tint = model.accentColor,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun HomeVoiceModeChipRow(
    preferences: com.masgumai.iot.data.preferences.UserPreferences,
    onToggleMode: () -> Unit,
    onPause15m: () -> Unit,
    onPause1h: () -> Unit,
    onResume: () -> Unit,
    onOpenVoiceSettings: () -> Unit
) {
    val is24h = preferences.voiceControlMode == VoiceControlMode.ALWAYS_ON_24H
    val isPaused = is24h && preferences.voicePausedUntilMillis > System.currentTimeMillis()
    val chipLabel = if (is24h) "Mendengarkan 'Halo MasGum'" else "Mode Manual"

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item {
            Surface(
                onClick = onToggleMode,
                shape = RoundedCornerShape(50),
                color = if (is24h && !isPaused) GreenOnContainer else MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("home_voice_mode_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (is24h) Icons.Outlined.Hearing else Icons.Outlined.TouchApp,
                        contentDescription = chipLabel,
                        tint = if (is24h && !isPaused) GreenOn else BluePrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = chipLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (is24h && !isPaused) GreenOn else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (is24h) {
            if (isPaused) {
                item {
                    AssistChip(
                        onClick = onResume,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.PlayCircleOutline,
                                contentDescription = null,
                                tint = BluePrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text("Lanjutkan Suara") },
                        modifier = Modifier.testTag("home_voice_resume_chip")
                    )
                }
            } else {
                item {
                    AssistChip(
                        onClick = onPause15m,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.PauseCircleOutline,
                                contentDescription = null,
                                tint = AmberWarning,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text("Jeda 15m") },
                        modifier = Modifier.testTag("home_voice_pause_15m_chip")
                    )
                }
                item {
                    AssistChip(
                        onClick = onPause1h,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.PauseCircleOutline,
                                contentDescription = null,
                                tint = AmberWarning,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text("Jeda 1j") },
                        modifier = Modifier.testTag("home_voice_pause_1h_chip")
                    )
                }
            }
        }

        item {
            AssistChip(
                onClick = onOpenVoiceSettings,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = null,
                        tint = BluePrimary,
                        modifier = Modifier.size(18.dp)
                    )
                },
                label = { Text("Pengaturan Suara") },
                modifier = Modifier.testTag("home_open_voice_settings_chip")
            )
        }
    }
}

@Composable
private fun HomeEmptyMascotState(
    onAddDevice: () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MasGumMascot(modifier = Modifier.size(144.dp))
            Text(
                text = "Belum ada perangkat",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Belum ada perangkat. Yuk tambahkan AC atau TV pertamamu",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onAddDevice,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("empty_add_device_button")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Tambah Perangkat", fontWeight = FontWeight.Bold)
            }
        }
    }
}
