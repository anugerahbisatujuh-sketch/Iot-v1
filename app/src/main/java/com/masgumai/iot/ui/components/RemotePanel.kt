package com.masgumai.iot.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Mouse
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.masgumai.iot.core.model.Capability
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.MediaAction
import com.masgumai.iot.core.model.RemoteKey
import com.masgumai.iot.core.model.TvApp
import com.masgumai.iot.ui.theme.BluePrimary
import com.masgumai.iot.ui.theme.BluePrimaryDark
import com.masgumai.iot.ui.theme.BlueSkyAccent
import com.masgumai.iot.ui.theme.GreenOn
import com.masgumai.iot.ui.theme.RedError
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.math.roundToInt

enum class RemoteControlMode(val label: String) {
    BUTTONS("Tombol"),
    TOUCHPAD("Touchpad")
}

/**
 * Panel Remote TV generik yang merender seluruh kontrol berdasarkan daftar [Capability] perangkat,
 * bukan hardcode merek, agar TV merek lain nantinya otomatis memakai UI yang sama.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemotePanel(
    device: Device,
    isControlsEnabled: Boolean,
    installedApps: List<TvApp>,
    isLoadingApps: Boolean,
    onCommand: (Command) -> Unit,
    onLoadInstalledApps: () -> Unit,
    modifier: Modifier = Modifier
) {
    val capabilities = device.capabilities
    val hasRemoteKeys = capabilities.any { it is Capability.RemoteKeys }
    val hasTouchpad = capabilities.any { it is Capability.Touchpad }
    val hasVolume = capabilities.any { it is Capability.Volume }
    val hasChannel = capabilities.any { it is Capability.ChannelControl }
    val hasMedia = capabilities.any { it is Capability.MediaControl }
    val hasApps = capabilities.any { it is Capability.AppLauncher }

    var activeMode by remember(hasRemoteKeys, hasTouchpad) {
        mutableStateOf(
            if (hasRemoteKeys) RemoteControlMode.BUTTONS else RemoteControlMode.TOUCHPAD
        )
    }
    var showNumpad by remember { mutableStateOf(false) }
    var showAppsSheet by remember { mutableStateOf(false) }
    var appSearchQuery by remember { mutableStateOf("") }

    if (showAppsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAppsSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Aplikasi Terpasang di TV",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = onLoadInstalledApps,
                        enabled = !isLoadingApps
                    ) {
                        Text("Muat Ulang")
                    }
                }

                OutlinedTextField(
                    value = appSearchQuery,
                    onValueChange = { appSearchQuery = it },
                    label = { Text("Cari aplikasi TV") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                when {
                    isLoadingApps -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(26.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Mengambil daftar aplikasi dari TV...")
                        }
                    }

                    installedApps.isEmpty() -> {
                        Text(
                            text = "Daftar aplikasi belum tersedia. Pastikan TV menyala dan sudah terhubung.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 18.dp)
                        )
                    }

                    else -> {
                        val filtered = installedApps.filter {
                            appSearchQuery.isBlank() ||
                                it.title.contains(appSearchQuery, ignoreCase = true) ||
                                it.id.contains(appSearchQuery, ignoreCase = true)
                        }
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(340.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filtered, key = { it.id }) { app ->
                                Surface(
                                    onClick = {
                                        onCommand(Command.LaunchApp(appId = app.id, appName = app.title))
                                        showAppsSheet = false
                                    },
                                    enabled = isControlsEnabled,
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Apps,
                                            contentDescription = null,
                                            tint = BluePrimary
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = app.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = app.id,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = "Buka",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = BluePrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (isControlsEnabled) 1f else 0.5f),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Mode switcher: Tombol | Touchpad
        if (hasRemoteKeys || hasTouchpad) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (hasRemoteKeys) {
                        ModeSwitcherTab(
                            label = RemoteControlMode.BUTTONS.label,
                            icon = Icons.Outlined.TouchApp,
                            selected = activeMode == RemoteControlMode.BUTTONS,
                            onClick = { activeMode = RemoteControlMode.BUTTONS },
                            testTag = "remote_mode_tombol",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (hasTouchpad) {
                        ModeSwitcherTab(
                            label = RemoteControlMode.TOUCHPAD.label,
                            icon = Icons.Outlined.Mouse,
                            selected = activeMode == RemoteControlMode.TOUCHPAD,
                            onClick = { activeMode = RemoteControlMode.TOUCHPAD },
                            testTag = "remote_mode_touchpad",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Area utama: D-Pad / Tombol atau Touchpad
        AnimatedContent(targetState = activeMode, label = "remoteModeSwitch") { mode ->
            when {
                mode == RemoteControlMode.TOUCHPAD && hasTouchpad -> {
                    TouchpadControlSection(
                        enabled = isControlsEnabled,
                        hasRemoteKeys = hasRemoteKeys,
                        onCommand = onCommand
                    )
                }

                hasRemoteKeys -> {
                    DirectionalPadSection(
                        enabled = isControlsEnabled,
                        onCommand = onCommand
                    )
                }
            }
        }

        // Baris navigasi cepat (Back / Home / Menu / Info)
        if (hasRemoteKeys) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RemoteActionPill(
                    label = "Kembali",
                    icon = Icons.AutoMirrored.Outlined.ArrowBack,
                    enabled = isControlsEnabled,
                    onClick = { onCommand(Command.SendKey(RemoteKey.BACK)) },
                    testTag = "remote_key_back",
                    modifier = Modifier.weight(1f)
                )
                RemoteActionPill(
                    label = "Beranda",
                    icon = Icons.Outlined.Home,
                    enabled = isControlsEnabled,
                    onClick = { onCommand(Command.SendKey(RemoteKey.HOME)) },
                    testTag = "remote_key_home",
                    modifier = Modifier.weight(1f)
                )
                RemoteActionPill(
                    label = "Menu",
                    icon = Icons.Outlined.Menu,
                    enabled = isControlsEnabled,
                    onClick = { onCommand(Command.SendKey(RemoteKey.MENU)) },
                    testTag = "remote_key_menu",
                    modifier = Modifier.weight(1f)
                )
                RemoteActionPill(
                    label = "Info",
                    icon = Icons.Outlined.Info,
                    enabled = isControlsEnabled,
                    onClick = { onCommand(Command.SendKey(RemoteKey.INFO)) },
                    testTag = "remote_key_info",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Volume (+/- / Mute) dan Channel (+/- / List) berdampingan
        if (hasVolume || hasChannel) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (hasVolume) {
                    RockerControlCard(
                        title = "Volume",
                        subtitle = buildString {
                            append(device.state.volume?.let { "$it%" } ?: "Audio")
                            if (device.state.isMuted == true) append(" • Bisukan")
                        },
                        enabled = isControlsEnabled,
                        upIcon = Icons.Outlined.Add,
                        upDescription = "Naikkan volume",
                        onUpRepeat = { onCommand(Command.VolumeUp) },
                        upTestTag = "remote_vol_up",
                        centerIcon = Icons.AutoMirrored.Outlined.VolumeOff,
                        centerLabel = if (device.state.isMuted == true) "Suara" else "Bisukan",
                        onCenterClick = {
                            val nextMuted = !(device.state.isMuted ?: false)
                            onCommand(Command.SetMute(nextMuted))
                        },
                        centerTestTag = "remote_vol_mute",
                        downIcon = Icons.Outlined.Remove,
                        downDescription = "Turunkan volume",
                        onDownRepeat = { onCommand(Command.VolumeDown) },
                        downTestTag = "remote_vol_down",
                        modifier = Modifier.weight(1f)
                    )
                }

                if (hasChannel) {
                    RockerControlCard(
                        title = "Channel",
                        subtitle = "Siaran TV",
                        enabled = isControlsEnabled,
                        upIcon = Icons.Outlined.KeyboardArrowUp,
                        upDescription = "Channel berikutnya",
                        onUpRepeat = { onCommand(Command.ChannelUp) },
                        upTestTag = "remote_ch_up",
                        centerIcon = Icons.AutoMirrored.Outlined.List,
                        centerLabel = "Daftar",
                        onCenterClick = { onCommand(Command.SendKey(RemoteKey.LIST)) },
                        centerTestTag = "remote_ch_list",
                        downIcon = Icons.Outlined.KeyboardArrowDown,
                        downDescription = "Channel sebelumnya",
                        onDownRepeat = { onCommand(Command.ChannelDown) },
                        downTestTag = "remote_ch_down",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Kontrol pemutaran media (Play, Pause, Stop, Rewind, Fast Forward)
        if (hasMedia) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Kontrol Media",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        MediaIconButton(
                            icon = Icons.Outlined.FastRewind,
                            description = "Mundur Cepat",
                            enabled = isControlsEnabled,
                            onClick = { onCommand(Command.Media(MediaAction.REWIND)) },
                            testTag = "remote_media_rewind"
                        )
                        MediaIconButton(
                            icon = Icons.Outlined.PlayArrow,
                            description = "Putar",
                            enabled = isControlsEnabled,
                            highlighted = true,
                            onClick = { onCommand(Command.Media(MediaAction.PLAY)) },
                            testTag = "remote_media_play"
                        )
                        MediaIconButton(
                            icon = Icons.Outlined.Pause,
                            description = "Jeda",
                            enabled = isControlsEnabled,
                            onClick = { onCommand(Command.Media(MediaAction.PAUSE)) },
                            testTag = "remote_media_pause"
                        )
                        MediaIconButton(
                            icon = Icons.Outlined.Stop,
                            description = "Berhenti",
                            enabled = isControlsEnabled,
                            onClick = { onCommand(Command.Media(MediaAction.STOP)) },
                            testTag = "remote_media_stop"
                        )
                        MediaIconButton(
                            icon = Icons.Outlined.FastForward,
                            description = "Maju Cepat",
                            enabled = isControlsEnabled,
                            onClick = { onCommand(Command.Media(MediaAction.FASTFORWARD)) },
                            testTag = "remote_media_ff"
                        )
                    }
                }
            }
        }

        // Tombol warna (Merah, Hijau, Kuning, Biru) + Numpad lipat (0–9, *, -, List)
        if (hasRemoteKeys) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ColorKeyDotButton("Merah", Color(0xFFEF4444), isControlsEnabled) {
                            onCommand(Command.SendKey(RemoteKey.RED))
                        }
                        ColorKeyDotButton("Hijau", Color(0xFF22C55E), isControlsEnabled) {
                            onCommand(Command.SendKey(RemoteKey.GREEN))
                        }
                        ColorKeyDotButton("Kuning", Color(0xFFF59E0B), isControlsEnabled) {
                            onCommand(Command.SendKey(RemoteKey.YELLOW))
                        }
                        ColorKeyDotButton("Biru", Color(0xFF0A6CF0), isControlsEnabled) {
                            onCommand(Command.SendKey(RemoteKey.BLUE))
                        }
                        OutlinedButton(
                            onClick = { showNumpad = !showNumpad },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("remote_toggle_numpad")
                        ) {
                            Text(if (showNumpad) "Tutup 0–9" else "Angka 0–9")
                        }
                    }

                    AnimatedVisibility(visible = showNumpad) {
                        NumpadGrid(
                            enabled = isControlsEnabled,
                            onKeyPress = { key -> onCommand(Command.SendKey(key)) }
                        )
                    }
                }
            }
        }

        // Peluncur Aplikasi TV (Shortcut populer + Daftar lengkap dari TV)
        if (hasApps) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Aplikasi TV",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = {
                                showAppsSheet = true
                                onLoadInstalledApps()
                            },
                            enabled = isControlsEnabled,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("remote_all_apps_button")
                        ) {
                            Icon(Icons.Outlined.Apps, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Semua Aplikasi")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppShortcutButton(
                            label = "Netflix",
                            accent = Color(0xFFE50914),
                            enabled = isControlsEnabled,
                            onClick = { onCommand(Command.LaunchApp("netflix", "Netflix")) },
                            testTag = "remote_app_netflix",
                            modifier = Modifier.weight(1f)
                        )
                        AppShortcutButton(
                            label = "YouTube",
                            accent = Color(0xFFFF0000),
                            enabled = isControlsEnabled,
                            onClick = { onCommand(Command.LaunchApp("youtube.leanback.v4", "YouTube")) },
                            testTag = "remote_app_youtube",
                            modifier = Modifier.weight(1f)
                        )
                        AppShortcutButton(
                            label = "Prime",
                            accent = Color(0xFF00A8E1),
                            enabled = isControlsEnabled,
                            onClick = { onCommand(Command.LaunchApp("amazon", "Prime Video")) },
                            testTag = "remote_app_prime",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeSwitcherTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) BluePrimary else Color.Transparent,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DirectionalPadSection(
    enabled: Boolean,
    onCommand: (Command) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(232.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                RepeatingDirectionButton(
                    icon = Icons.Outlined.KeyboardArrowUp,
                    description = "Arah Atas",
                    enabled = enabled,
                    onRepeatTick = { onCommand(Command.SendKey(RemoteKey.UP)) },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp)
                        .testTag("remote_dpad_up")
                )

                RepeatingDirectionButton(
                    icon = Icons.Outlined.KeyboardArrowDown,
                    description = "Arah Bawah",
                    enabled = enabled,
                    onRepeatTick = { onCommand(Command.SendKey(RemoteKey.DOWN)) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                        .testTag("remote_dpad_down")
                )

                RepeatingDirectionButton(
                    icon = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    description = "Arah Kiri",
                    enabled = enabled,
                    onRepeatTick = { onCommand(Command.SendKey(RemoteKey.LEFT)) },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 10.dp)
                        .testTag("remote_dpad_left")
                )

                RepeatingDirectionButton(
                    icon = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    description = "Arah Kanan",
                    enabled = enabled,
                    onRepeatTick = { onCommand(Command.SendKey(RemoteKey.RIGHT)) },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 10.dp)
                        .testTag("remote_dpad_right")
                )

                // Tombol OK di tengah
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onCommand(Command.SendKey(RemoteKey.ENTER))
                    },
                    enabled = enabled,
                    shape = CircleShape,
                    color = BluePrimary,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .size(84.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("remote_dpad_ok")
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
                        Text(
                            text = "OK",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TouchpadControlSection(
    enabled: Boolean,
    hasRemoteKeys: Boolean,
    onCommand: (Command) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(226.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .border(
                        width = 1.5.dp,
                        color = BluePrimary.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(20.dp)
                    )
                    .pointerInput(enabled) {
                        if (!enabled) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var didDrag = false
                            var usedTwoFingers = false
                            var totalMove = 0f
                            var lastSinglePos = down.position
                            var lastCentroid: Offset? = null
                            var accumDx = 0f
                            var accumDy = 0f

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break

                                if (pressed.size >= 2) {
                                    usedTwoFingers = true
                                    val centroid = Offset(
                                        x = pressed.map { it.position.x }.average().toFloat(),
                                        y = pressed.map { it.position.y }.average().toFloat()
                                    )
                                    val prev = lastCentroid
                                    if (prev != null) {
                                        val dx = centroid.x - prev.x
                                        val dy = centroid.y - prev.y
                                        accumDx += dx * 0.7f
                                        accumDy += dy * 0.7f
                                        val sdx = accumDx.roundToInt()
                                        val sdy = accumDy.roundToInt()
                                        if (sdx != 0 || sdy != 0) {
                                            accumDx -= sdx
                                            accumDy -= sdy
                                            onCommand(Command.PointerScroll(sdx, sdy))
                                        }
                                    }
                                    lastCentroid = centroid
                                    pressed.forEach { it.consume() }
                                } else {
                                    lastCentroid = null
                                    val active = pressed.first()
                                    val delta = active.position - lastSinglePos
                                    lastSinglePos = active.position
                                    totalMove += hypot(delta.x, delta.y)
                                    if (totalMove > viewConfiguration.touchSlop) {
                                        didDrag = true
                                    }
                                    if (didDrag) {
                                        accumDx += delta.x * 1.45f
                                        accumDy += delta.y * 1.45f
                                        val mdx = accumDx.roundToInt()
                                        val mdy = accumDy.roundToInt()
                                        if (mdx != 0 || mdy != 0) {
                                            accumDx -= mdx
                                            accumDy -= mdy
                                            onCommand(Command.PointerMove(mdx, mdy))
                                        }
                                        active.consume()
                                    }
                                }
                            }

                            if (!didDrag && !usedTwoFingers) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCommand(Command.PointerClick)
                            }
                        }
                    }
                    .testTag("remote_touchpad_area"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Mouse,
                        contentDescription = null,
                        tint = BluePrimary.copy(alpha = 0.75f),
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = "Geser 1 jari untuk kursor • Ketuk untuk klik",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Geser 2 jari untuk menggulir layar TV",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCommand(Command.PointerClick)
                    },
                    enabled = enabled,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("remote_touchpad_click_btn")
                ) {
                    Text("Klik Kursor")
                }
                if (hasRemoteKeys) {
                    OutlinedButton(
                        onClick = { onCommand(Command.SendKey(RemoteKey.EXIT)) },
                        enabled = enabled,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                    ) {
                        Text("Keluar")
                    }
                }
            }
        }
    }
}

@Composable
private fun RepeatingDirectionButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onRepeatTick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    LaunchedEffect(isPressed, enabled) {
        if (isPressed && enabled) {
            delay(280L)
            while (true) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onRepeatTick()
                delay(100L) // ~10x/detik
            }
        }
    }

    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onRepeatTick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(54.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

@Composable
private fun RockerControlCard(
    title: String,
    subtitle: String,
    enabled: Boolean,
    upIcon: ImageVector,
    upDescription: String,
    onUpRepeat: () -> Unit,
    upTestTag: String,
    centerIcon: ImageVector,
    centerLabel: String,
    onCenterClick: () -> Unit,
    centerTestTag: String,
    downIcon: ImageVector,
    downDescription: String,
    onDownRepeat: () -> Unit,
    downTestTag: String,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            RepeatingPillButton(
                icon = upIcon,
                description = upDescription,
                enabled = enabled,
                onRepeatTick = onUpRepeat,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(upTestTag)
            )
            FilledTonalButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCenterClick()
                },
                enabled = enabled,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag(centerTestTag)
            ) {
                Icon(centerIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(centerLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            RepeatingPillButton(
                icon = downIcon,
                description = downDescription,
                enabled = enabled,
                onRepeatTick = onDownRepeat,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(downTestTag)
            )
        }
    }
}

@Composable
private fun RepeatingPillButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onRepeatTick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    LaunchedEffect(isPressed, enabled) {
        if (isPressed && enabled) {
            delay(280L)
            while (true) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onRepeatTick()
                delay(100L) // ~10x/detik
            }
        }
    }

    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onRepeatTick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.minimumInteractiveComponentSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun RemoteActionPill(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = BluePrimary,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MediaIconButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = enabled,
        shape = CircleShape,
        color = if (highlighted) BluePrimary else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = if (highlighted) Color.White else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun ColorKeyDotButton(
    label: String,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = enabled,
        shape = CircleShape,
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.5.dp, color),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(40.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

@Composable
private fun NumpadGrid(
    enabled: Boolean,
    onKeyPress: (RemoteKey) -> Unit
) {
    val rows = listOf(
        listOf(RemoteKey.NUM_1, RemoteKey.NUM_2, RemoteKey.NUM_3),
        listOf(RemoteKey.NUM_4, RemoteKey.NUM_5, RemoteKey.NUM_6),
        listOf(RemoteKey.NUM_7, RemoteKey.NUM_8, RemoteKey.NUM_9),
        listOf(RemoteKey.ASTERISK, RemoteKey.NUM_0, RemoteKey.DASH)
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { key ->
                    val haptic = LocalHapticFeedback.current
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onKeyPress(key)
                        },
                        enabled = enabled,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(
                            text = key.labelId,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
        OutlinedButton(
            onClick = { onKeyPress(RemoteKey.LIST) },
            enabled = enabled,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Icon(Icons.AutoMirrored.Outlined.List, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Daftar Channel (LIST)")
        }
    }
}

@Composable
private fun AppShortcutButton(
    label: String,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onClick()
        },
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(50.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
