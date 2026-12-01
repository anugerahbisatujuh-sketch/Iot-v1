package com.masgumai.iot.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeDown
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.masgumai.iot.core.model.Capability
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.DeviceState
import com.masgumai.iot.core.model.MediaAction
import com.masgumai.iot.drivers.onvif.OnvifProtocol
import com.masgumai.iot.transport.RtspPlayerView
import com.masgumai.iot.ui.theme.AmberGlow
import com.masgumai.iot.ui.theme.EmeraldOnline
import kotlin.math.roundToInt

/**
 * Kartu perangkat berbasis Capability.
 * Menggambar seluruh kontrol secara otomatis dari daftar device.capabilities tanpa kode per perangkat.
 */
@Composable
fun DeviceCard(
    device: Device,
    roomName: String?,
    isBusy: Boolean,
    onCommand: (Command) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("device_card_${device.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (device.state.isOn == true) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = device.type.icon(),
                            contentDescription = device.type.labelId,
                            tint = if (device.state.isOn == true) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusDotBadge(isOnline = device.state.isOnline)
                        if (!roomName.isNullOrBlank()) {
                            Text(
                                text = roomName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = device.address,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(
                    onClick = { onCommand(Command.RefreshState) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("device_refresh_${device.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Perbarui status perangkat"
                    )
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("device_menu_${device.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = "Menu perangkat"
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Ubah Nama, Ruangan & Alias") },
                            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Hapus Perangkat", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            if (isBusy) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (device.aliases.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Alias suara: ${device.aliases.joinToString(", ")}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            device.metadata["wol_hint"]?.let { wolHint ->
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                ) {
                    Text(
                        text = if (device.macAddress.isNullOrBlank()) {
                            "Tip Wake-on-LAN: $wolHint dan isi alamat MAC di menu Ubah."
                        } else {
                            "Wake-on-LAN siap (${device.macAddress}) • $wolHint"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            Spacer(modifier = Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                device.capabilities.forEach { capability ->
                    RenderCapabilityControl(
                        deviceId = device.id,
                        capability = capability,
                        state = device.state,
                        onCommand = onCommand
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusDotBadge(isOnline: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (isOnline) EmeraldOnline else AmberGlow)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = if (isOnline) "Aktif" else "Siaga",
            style = MaterialTheme.typography.labelMedium,
            color = if (isOnline) EmeraldOnline else AmberGlow
        )
    }
}

/**
 * Dispatcher Composable berbasis tipe Capability.
 * Menambah kontrol baru cukup menambah satu cabang di sini dan satu Composable di bawah.
 */
@Composable
fun RenderCapabilityControl(
    deviceId: String,
    capability: Capability,
    state: DeviceState,
    onCommand: (Command) -> Unit
) {
    when (capability) {
        Capability.OnOff -> OnOffControl(deviceId, state.isOn ?: false, onCommand)
        is Capability.Dimmer -> DimmerControl(capability, state.brightness ?: capability.min, onCommand)
        is Capability.ColorTemp -> ColorTempControl(capability, state.colorTempKelvin ?: 4000, onCommand)
        Capability.Color -> ColorControl(state.colorHex ?: "#22D3EE", onCommand)
        is Capability.Temperature -> TemperatureControl(capability, state.targetTemp ?: 24, state.currentTemp, onCommand)
        is Capability.Mode -> ModeControl(capability, state.mode, onCommand)
        is Capability.FanSpeed -> FanSpeedControl(capability, state.fanSpeed, onCommand)
        Capability.Volume -> VolumeControl(state.volume ?: 15, state.isMuted ?: false, onCommand)
        is Capability.InputSource -> InputSourceControl(capability, state.inputSource, onCommand)
        Capability.LockUnlock -> LockUnlockControl(state.isLocked ?: true, onCommand)
        Capability.OpenClose -> OpenCloseControl(state.isOpen ?: false, onCommand)
        Capability.PositionPercent -> PositionPercentControl(state.positionPercent ?: 0, onCommand)
        is Capability.VideoStream -> VideoStreamControl(capability.url, onCommand)
        is Capability.VacuumControl -> VacuumControlRow(capability, state.vacuumStatus, onCommand)
        is Capability.SensorReading -> SensorReadingControl(capability, state.sensorValue)
        Capability.ChannelControl -> ChannelQuickControl(onCommand)
        Capability.MediaControl -> MediaQuickControl(onCommand)
        Capability.DisplayLight -> DisplayLightControl(deviceId, state.displayLightOn ?: false, onCommand)
        Capability.TurboMode -> TurboModeControl(deviceId, state.isTurbo ?: false, onCommand)
        Capability.QuietMode -> QuietModeControl(deviceId, state.isQuiet ?: false, onCommand)
        is Capability.VerticalSwing -> VerticalSwingControl(capability, state.verticalSwing, onCommand)
        Capability.RemoteKeys,
        Capability.Touchpad,
        Capability.AppLauncher,
        Capability.TextInput -> Unit // Ditampilkan lengkap pada RemotePanel / RemoteScreen
    }
}

@Composable
private fun OnOffControl(
    deviceId: String,
    isOn: Boolean,
    onCommand: (Command) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text("Daya", style = MaterialTheme.typography.titleMedium)
            Text(
                text = if (isOn) "Menyala" else "Mati",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = isOn,
            onCheckedChange = { onCommand(Command.SetPower(it)) },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("switch_power_$deviceId")
        )
    }
}

@Composable
private fun TemperatureControl(
    cap: Capability.Temperature,
    targetTemp: Int,
    currentTemp: Float?,
    onCommand: (Command) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Suhu Target", style = MaterialTheme.typography.labelLarge)
                Text(
                    text = "${targetTemp}°C",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (currentTemp != null) {
                    Text(
                        text = "Suhu ruang: ${currentTemp.roundToInt()}°C",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalIconButton(
                    onClick = {
                        val next = (targetTemp - cap.step).coerceAtLeast(cap.min)
                        onCommand(Command.SetTemperature(next))
                    },
                    enabled = targetTemp > cap.min,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Outlined.Remove, contentDescription = "Turunkan suhu")
                }

                FilledTonalIconButton(
                    onClick = {
                        val next = (targetTemp + cap.step).coerceAtMost(cap.max)
                        onCommand(Command.SetTemperature(next))
                    },
                    enabled = targetTemp < cap.max,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Naikkan suhu")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModeControl(
    cap: Capability.Mode,
    currentMode: String?,
    onCommand: (Command) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Mode Operasi", style = MaterialTheme.typography.labelLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            cap.options.forEach { option ->
                val selected = currentMode.equals(option, ignoreCase = true)
                FilterChip(
                    selected = selected,
                    onClick = { onCommand(Command.SetMode(option)) },
                    label = { Text(option) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FanSpeedControl(
    cap: Capability.FanSpeed,
    currentSpeed: String?,
    onCommand: (Command) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Kecepatan Kipas", style = MaterialTheme.typography.labelLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            cap.options.forEach { option ->
                val selected = currentSpeed.equals(option, ignoreCase = true)
                FilterChip(
                    selected = selected,
                    onClick = { onCommand(Command.SetFanSpeed(option)) },
                    label = { Text(option) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                )
            }
        }
    }
}

@Composable
private fun DimmerControl(
    cap: Capability.Dimmer,
    brightness: Int,
    onCommand: (Command) -> Unit
) {
    var sliderVal by remember(brightness) { mutableFloatStateOf(brightness.toFloat()) }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Kecerahan", style = MaterialTheme.typography.labelLarge)
            Text("${sliderVal.roundToInt()}%", style = MaterialTheme.typography.labelMedium)
        }
        Slider(
            value = sliderVal,
            onValueChange = { sliderVal = it },
            onValueChangeFinished = { onCommand(Command.SetBrightness(sliderVal.roundToInt())) },
            valueRange = cap.min.toFloat()..cap.max.toFloat()
        )
    }
}

@Composable
private fun ColorTempControl(
    cap: Capability.ColorTemp,
    kelvin: Int,
    onCommand: (Command) -> Unit
) {
    var sliderVal by remember(kelvin) { mutableFloatStateOf(kelvin.toFloat()) }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Temperatur Warna", style = MaterialTheme.typography.labelLarge)
            Text("${sliderVal.roundToInt()}K", style = MaterialTheme.typography.labelMedium)
        }
        Slider(
            value = sliderVal,
            onValueChange = { sliderVal = it },
            onValueChangeFinished = { onCommand(Command.SetColorTemp(sliderVal.roundToInt())) },
            valueRange = cap.minKelvin.toFloat()..cap.maxKelvin.toFloat()
        )
    }
}

@Composable
private fun ColorControl(
    currentHex: String,
    onCommand: (Command) -> Unit
) {
    val swatches = listOf(
        "#FFFFFF" to Color(0xFFFFFFFF),
        "#F59E0B" to Color(0xFFF59E0B),
        "#22D3EE" to Color(0xFF22D3EE),
        "#10B981" to Color(0xFF10B981),
        "#F43F5E" to Color(0xFFF43F5E),
        "#8B5CF6" to Color(0xFF8B5CF6)
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Warna Cahaya", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            swatches.forEach { (hex, color) ->
                val selected = currentHex.equals(hex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .padding(4.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = if (selected) 3.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        )
                        .clickable { onCommand(Command.SetColor(hex)) }
                )
            }
        }
    }
}

@Composable
private fun VolumeControl(
    volume: Int,
    isMuted: Boolean,
    onCommand: (Command) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Audio TV", style = MaterialTheme.typography.labelLarge)
                Text(
                    text = if (isMuted) "Dibisukan" else "Volume: $volume",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton(
                    onClick = { onCommand(Command.VolumeDown) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Outlined.VolumeDown, contentDescription = "Turunkan volume")
                }

                FilledTonalIconButton(
                    onClick = { onCommand(Command.SetMute(!isMuted)) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                        contentDescription = if (isMuted) "Aktifkan suara" else "Bisukan suara",
                        tint = if (isMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }

                FilledTonalIconButton(
                    onClick = { onCommand(Command.VolumeUp) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = "Naikkan volume")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InputSourceControl(
    cap: Capability.InputSource,
    currentInput: String?,
    onCommand: (Command) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Sumber Input", style = MaterialTheme.typography.labelLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            cap.options.forEach { src ->
                FilterChip(
                    selected = currentInput.equals(src, ignoreCase = true),
                    onClick = { onCommand(Command.SetInputSource(src)) },
                    label = { Text(src.replace("_", " ")) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                )
            }
        }
    }
}

@Composable
private fun LockUnlockControl(
    isLocked: Boolean,
    onCommand: (Command) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(
                imageVector = Icons.Outlined.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = if (isLocked) "Status: Terkunci (Proteksi Biometrik)" else "Status: Terbuka",
                style = MaterialTheme.typography.labelLarge
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
                onClick = { onCommand(Command.SetLock(true)) },
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Outlined.Lock, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Kunci")
            }
            Button(
                onClick = { onCommand(Command.SetLock(false)) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Outlined.LockOpen, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Buka Kunci")
            }
        }
    }
}

@Composable
private fun OpenCloseControl(
    isOpen: Boolean,
    onCommand: (Command) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(
                imageVector = Icons.Outlined.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = if (isOpen) "Posisi: Terbuka" else "Posisi: Tertutup",
                style = MaterialTheme.typography.labelLarge
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { onCommand(Command.SetOpenClose(true)) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
            ) {
                Text("Buka")
            }
            OutlinedButton(
                onClick = { onCommand(Command.SetOpenClose(false)) },
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
            ) {
                Text("Tutup")
            }
        }
    }
}

@Composable
private fun PositionPercentControl(
    percent: Int,
    onCommand: (Command) -> Unit
) {
    var sliderVal by remember(percent) { mutableFloatStateOf(percent.toFloat()) }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Posisi Bukaan", style = MaterialTheme.typography.labelLarge)
            Text("${sliderVal.roundToInt()}%", style = MaterialTheme.typography.labelMedium)
        }
        Slider(
            value = sliderVal,
            onValueChange = { sliderVal = it },
            onValueChangeFinished = { onCommand(Command.SetPositionPercent(sliderVal.roundToInt())) },
            valueRange = 0f..100f
        )
    }
}

@Composable
private fun VideoStreamControl(
    url: String,
    onCommand: (Command) -> Unit
) {
    var showStream by remember { mutableStateOf(false) }
    val sanitizedUrl = remember(url) { OnvifProtocol.stripRtspCredentials(url) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Live View CCTV (RTSP)", style = MaterialTheme.typography.labelLarge)
                Text(
                    text = sanitizedUrl,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilledTonalButton(
                onClick = {
                    showStream = !showStream
                    onCommand(if (showStream) Command.StartStream else Command.StopStream)
                },
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Outlined.Videocam, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (showStream) "Tutup Stream" else "Tampilkan Live")
            }
        }
        AnimatedVisibility(visible = showStream) {
            RtspPlayerView(
                rtspUrl = sanitizedUrl,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(MaterialTheme.shapes.medium)
            )
        }
    }
}

@Composable
private fun VacuumControlRow(
    cap: Capability.VacuumControl,
    status: String?,
    onCommand: (Command) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Status Robot: ${status ?: "Siaga"}",
            style = MaterialTheme.typography.labelLarge
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            if (cap.start) {
                FilledTonalButton(
                    onClick = { onCommand(Command.VacuumStart) },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Mulai")
                }
            }
            if (cap.pause) {
                OutlinedButton(
                    onClick = { onCommand(Command.VacuumPause) },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Outlined.Pause, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Jeda")
                }
            }
            if (cap.dock) {
                OutlinedButton(
                    onClick = { onCommand(Command.VacuumDock) },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Outlined.Home, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Dock")
                }
            }
        }
    }
}

@Composable
private fun SensorReadingControl(
    cap: Capability.SensorReading,
    value: String?
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(cap.label, style = MaterialTheme.typography.labelLarge)
            Text(
                text = "${value ?: "--"} ${cap.unit}".trim(),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun ChannelQuickControl(onCommand: (Command) -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Channel TV", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton(
                    onClick = { onCommand(Command.ChannelDown) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Channel sebelumnya")
                }
                FilledTonalIconButton(
                    onClick = { onCommand(Command.ChannelUp) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Channel berikutnya")
                }
            }
        }
    }
}

@Composable
private fun MediaQuickControl(onCommand: (Command) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilledTonalButton(
            onClick = { onCommand(Command.Media(MediaAction.PLAY)) },
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
        ) {
            Icon(Icons.Outlined.PlayArrow, contentDescription = null)
            Spacer(modifier = Modifier.width(4.dp))
            Text("Putar")
        }
        OutlinedButton(
            onClick = { onCommand(Command.Media(MediaAction.PAUSE)) },
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
        ) {
            Icon(Icons.Outlined.Pause, contentDescription = null)
            Spacer(modifier = Modifier.width(4.dp))
            Text("Jeda")
        }
        OutlinedButton(
            onClick = { onCommand(Command.Media(MediaAction.STOP)) },
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
        ) {
            Icon(Icons.Outlined.Stop, contentDescription = null)
            Spacer(modifier = Modifier.width(4.dp))
            Text("Stop")
        }
    }
}

@Composable
private fun DisplayLightControl(
    deviceId: String,
    isOn: Boolean,
    onCommand: (Command) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Lampu Display AC", style = MaterialTheme.typography.titleMedium)
            Text(
                text = if (isOn) "Menyala" else "Mati",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = isOn,
            onCheckedChange = { onCommand(Command.SetDisplayLight(it)) },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("switch_display_light_$deviceId")
        )
    }
}

@Composable
private fun TurboModeControl(
    deviceId: String,
    isTurbo: Boolean,
    onCommand: (Command) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Mode Turbo", style = MaterialTheme.typography.titleMedium)
            Text(
                text = if (isTurbo) "Aktif (pendinginan cepat)" else "Tidak aktif",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = isTurbo,
            onCheckedChange = { onCommand(Command.SetTurbo(it)) },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("switch_turbo_$deviceId")
        )
    }
}

@Composable
private fun QuietModeControl(
    deviceId: String,
    isQuiet: Boolean,
    onCommand: (Command) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Mode Senyap (Quiet)", style = MaterialTheme.typography.titleMedium)
            Text(
                text = if (isQuiet) "Aktif (suara hening)" else "Tidak aktif",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = isQuiet,
            onCheckedChange = { onCommand(Command.SetQuiet(it)) },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("switch_quiet_$deviceId")
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VerticalSwingControl(
    cap: Capability.VerticalSwing,
    currentSwing: String?,
    onCommand: (Command) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Swing Atas-Bawah", style = MaterialTheme.typography.labelLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            cap.options.forEach { option ->
                val selected = currentSwing.equals(option, ignoreCase = true)
                FilterChip(
                    selected = selected,
                    onClick = { onCommand(Command.SetVerticalSwing(option)) },
                    label = { Text(option) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                )
            }
        }
    }
}
