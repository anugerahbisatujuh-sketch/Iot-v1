package com.masgumai.iot.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backspace
import androidx.compose.material.icons.outlined.Input
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.KeyboardReturn
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.masgumai.iot.core.driver.RemoteSessionStatus
import com.masgumai.iot.core.model.Capability
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.TvApp
import com.masgumai.iot.ui.components.RemotePanel
import com.masgumai.iot.ui.theme.AmberWarning
import com.masgumai.iot.ui.theme.AmberWarningContainer
import com.masgumai.iot.ui.theme.BluePrimary
import com.masgumai.iot.ui.theme.GrayOff
import com.masgumai.iot.ui.theme.GreenOn
import com.masgumai.iot.ui.theme.GreenOnContainer
import com.masgumai.iot.ui.theme.PinkOfflineContainer
import com.masgumai.iot.ui.theme.RedError

/**
 * Layar Remote TV penuh yang dibuka dari kartu TV atau bottom sheet detail.
 * Mengelola sesi WebSocket persisten (auto-reconnect) selama layar terbuka dan merender kontrol
 * generik dari daftar Capability perangkat via [RemotePanel].
 */
@Composable
fun RemoteScreen(
    device: Device?,
    sessionStatus: RemoteSessionStatus,
    installedApps: List<TvApp>,
    isLoadingApps: Boolean,
    useHardwareVolumeKeys: Boolean,
    onOpenRemoteSession: (Device) -> Unit,
    onCloseRemoteSession: (Device) -> Unit,
    onCommand: (Device, Command) -> Unit,
    onLoadInstalledApps: (Device) -> Unit,
    onRePairRemote: (Device) -> Unit,
    onToggleHardwareVolumeKeys: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    if (device == null) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Perangkat TV tidak ditemukan.",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    DisposableEffect(device.id) {
        onOpenRemoteSession(device)
        onDispose {
            onCloseRemoteSession(device)
        }
    }

    val haptic = LocalHapticFeedback.current
    var showKeyboardDialog by remember { mutableStateOf(false) }
    var showInputDialog by remember { mutableStateOf(false) }
    var keyboardText by remember { mutableStateOf("") }

    val inputCapability = remember(device.capabilities) {
        device.capabilities.filterIsInstance<Capability.InputSource>().firstOrNull()
    }
    val hasTextInput = remember(device.capabilities) {
        device.capabilities.any { it is Capability.TextInput }
    }
    val hasVolume = remember(device.capabilities) {
        device.capabilities.any { it is Capability.Volume }
    }

    val isSessionConnected = sessionStatus is RemoteSessionStatus.Connected
    val isControlsEnabled = device.state.isOnline || isSessionConnected

    if (showKeyboardDialog) {
        AlertDialog(
            onDismissRequest = { showKeyboardDialog = false },
            title = { Text("Keyboard TV") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Ketik kata kunci pencarian atau teks untuk dikirim langsung ke kolom teks TV.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = keyboardText,
                        onValueChange = { keyboardText = it },
                        label = { Text("Teks untuk TV") },
                        placeholder = { Text("Contoh: berita terkini") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("remote_keyboard_textfield")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onCommand(device, Command.DeleteText(1)) },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("remote_keyboard_delete")
                        ) {
                            Icon(Icons.Outlined.Backspace, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Hapus")
                        }
                        OutlinedButton(
                            onClick = { onCommand(device, Command.SendEnter) },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("remote_keyboard_enter")
                        ) {
                            Icon(Icons.Outlined.KeyboardReturn, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Enter")
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (keyboardText.isNotEmpty()) {
                            onCommand(device, Command.SendText(keyboardText))
                            keyboardText = ""
                        }
                    },
                    enabled = keyboardText.isNotEmpty(),
                    modifier = Modifier.testTag("remote_keyboard_send")
                ) {
                    Icon(Icons.Outlined.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Kirim")
                }
            },
            dismissButton = {
                TextButton(onClick = { showKeyboardDialog = false }) {
                    Text("Tutup")
                }
            }
        )
    }

    if (showInputDialog && inputCapability != null) {
        AlertDialog(
            onDismissRequest = { showInputDialog = false },
            title = { Text("Pilih Sumber Input TV") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    inputCapability.options.forEach { source ->
                        val selected = device.state.inputSource.equals(source, ignoreCase = true)
                        Surface(
                            onClick = {
                                onCommand(device, Command.SetInputSource(source))
                                showInputDialog = false
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) BluePrimary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = if (selected) BorderStroke(1.5.dp, BluePrimary) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = source.replace("_", " "),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) BluePrimary else MaterialTheme.colorScheme.onSurface
                                )
                                if (selected) {
                                    Text(
                                        text = "Aktif",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = BluePrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showInputDialog = false }) { Text("Tutup") }
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header TV: Nama, status koneksi, tombol Power (WOL), Input, Keyboard
            RemoteHeaderCard(
                device = device,
                sessionStatus = sessionStatus,
                hasInputSource = inputCapability != null,
                hasTextInput = hasTextInput,
                isControlsEnabled = isControlsEnabled,
                onPowerClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    val targetPower = !(device.state.isOn == true && device.state.isOnline)
                    onCommand(device, Command.SetPower(targetPower))
                },
                onOpenInput = { showInputDialog = true },
                onOpenKeyboard = { showKeyboardDialog = true }
            )

            // Peringatan khusus jika TV perlu dipasangkan ulang (client-key lama / izin kurang)
            if (sessionStatus is RemoteSessionStatus.Error && sessionStatus.requiresRePairing) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = AmberWarningContainer,
                    border = BorderStroke(1.dp, AmberWarning),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = AmberWarning)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Izin Remote Diperlukan",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = sessionStatus.message,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = { onRePairRemote(device) },
                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("remote_repair_button")
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pasangkan Ulang TV")
                        }
                    }
                }
            } else if (!isControlsEnabled) {
                // Penjelasan saat TV offline
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = PinkOfflineContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "TV sedang mati atau tidak terhubung di WiFi (${device.address}). Tombol remote dinonaktifkan sementara — tekan tombol Power di atas untuk mengirim Wake-on-LAN.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RedError,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            // Opsi cepat kontrol tombol volume fisik HP
            if (hasVolume) {
                FilterChip(
                    selected = useHardwareVolumeKeys,
                    onClick = { onToggleHardwareVolumeKeys(!useHardwareVolumeKeys) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    label = {
                        Text(
                            text = if (useHardwareVolumeKeys) {
                                "Tombol Volume HP -> TV: Aktif"
                            } else {
                                "Gunakan Tombol Volume HP untuk TV"
                            }
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = BluePrimary.copy(alpha = 0.16f),
                        selectedLabelColor = BluePrimary
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("remote_hardware_volume_chip")
                )
            }

            // Panel Remote generik berbasis Capability
            RemotePanel(
                device = device,
                isControlsEnabled = isControlsEnabled,
                installedApps = installedApps,
                isLoadingApps = isLoadingApps,
                onCommand = { cmd -> onCommand(device, cmd) },
                onLoadInstalledApps = { onLoadInstalledApps(device) }
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun RemoteHeaderCard(
    device: Device,
    sessionStatus: RemoteSessionStatus,
    hasInputSource: Boolean,
    hasTextInput: Boolean,
    isControlsEnabled: Boolean,
    onPowerClick: () -> Unit,
    onOpenInput: () -> Unit,
    onOpenKeyboard: () -> Unit
) {
    val (statusText, statusBg, statusColor) = when {
        sessionStatus is RemoteSessionStatus.Connected -> {
            val suffix = if (sessionStatus.hasPointerSocket) " • Pointer Siap" else ""
            Triple("Tersambung$suffix", GreenOnContainer, GreenOn)
        }
        sessionStatus is RemoteSessionStatus.Connecting -> {
            Triple("Menghubungkan sesi...", AmberWarningContainer, AmberWarning)
        }
        sessionStatus is RemoteSessionStatus.Reconnecting -> {
            Triple("Menyambung ulang (${sessionStatus.attempt})...", AmberWarningContainer, AmberWarning)
        }
        sessionStatus is RemoteSessionStatus.Error -> {
            Triple("Koneksi terganggu", PinkOfflineContainer, RedError)
        }
        device.state.isOnline -> {
            Triple("Online • ${device.address}", GreenOnContainer, GreenOn)
        }
        else -> {
            Triple("OFFLINE • ${device.address}", PinkOfflineContainer, RedError)
        }
    }

    val powerOn = device.state.isOn == true && device.state.isOnline

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = statusBg
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Link,
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = statusColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Tombol Power (mendukung WOL saat TV offline)
                Surface(
                    onClick = onPowerClick,
                    shape = CircleShape,
                    color = if (powerOn) GreenOn else if (!device.state.isOnline) AmberWarning else GrayOff,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .testTag("remote_power_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.PowerSettingsNew,
                            contentDescription = if (powerOn) "Matikan TV" else "Nyalakan TV (WOL)",
                            tint = Color.White
                        )
                    }
                }
            }

            if (hasInputSource || hasTextInput) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (hasInputSource) {
                        OutlinedButton(
                            onClick = onOpenInput,
                            enabled = isControlsEnabled,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("remote_header_input")
                        ) {
                            Icon(Icons.Outlined.Input, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = device.state.inputSource?.replace("_", " ") ?: "Input",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (hasTextInput) {
                        OutlinedButton(
                            onClick = onOpenKeyboard,
                            enabled = isControlsEnabled,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("remote_header_keyboard")
                        ) {
                            Icon(Icons.Outlined.Keyboard, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Keyboard")
                        }
                    }
                }
            }
        }
    }
}
