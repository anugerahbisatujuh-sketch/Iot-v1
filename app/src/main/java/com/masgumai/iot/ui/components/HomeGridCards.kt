package com.masgumai.iot.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DoorSliding
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.SettingsRemote
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.masgumai.iot.core.model.Capability
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.DeviceType
import com.masgumai.iot.ui.theme.AmberWarning
import com.masgumai.iot.ui.theme.AmberWarningContainer
import com.masgumai.iot.ui.theme.BluePrimary
import com.masgumai.iot.ui.theme.GrayOff
import com.masgumai.iot.ui.theme.GrayOffContainer
import com.masgumai.iot.ui.theme.GreenOn
import com.masgumai.iot.ui.theme.GreenOnContainer
import com.masgumai.iot.ui.theme.PinkOfflineContainer
import com.masgumai.iot.ui.theme.RedError

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeDeviceTileCard(
    device: Device,
    onCardClick: () -> Unit,
    onCardLongPress: () -> Unit,
    onQuickAction: (Command) -> Unit,
    onOpenRemote: (() -> Unit)? = null,
    onOpenLiveView: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val isOffline = !device.state.isOnline
    val isDemo = device.metadata["demo"] == "true"
    val hasOnOff = device.capabilities.any { it is Capability.OnOff }
    val supportsRemote = device.type == DeviceType.TV ||
        device.capabilities.any { it is Capability.RemoteKeys || it is Capability.Touchpad }

    val isVisualActive = when (device.type) {
        DeviceType.GATE -> device.state.isOpen == true
        DeviceType.DOOR_LOCK -> device.state.isLocked == false
        DeviceType.CAMERA -> device.state.isOnline
        else -> device.state.isOn == true
    }

    val (pillLabel, pillBg, pillTextColor) = resolveStatusPill(device, hasOnOff)

    val actionButtonBg by animateColorAsState(
        targetValue = when {
            isOffline -> GrayOff
            device.type == DeviceType.CAMERA -> BluePrimary
            device.type == DeviceType.GATE -> if (device.state.isOpen == true) AmberWarning else GreenOn
            device.type == DeviceType.DOOR_LOCK -> if (device.state.isLocked == false) AmberWarning else GreenOn
            device.state.isOn == true -> GreenOn
            else -> GrayOff
        },
        label = "powerButtonColor"
    )

    val cardScale by animateFloatAsState(
        targetValue = if (isVisualActive && !isOffline) 1f else 0.99f,
        animationSpec = spring(),
        label = "cardScale"
    )

    val cardShape = RoundedCornerShape(20.dp)

    Surface(
        shape = cardShape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(166.dp)
            .scale(cardScale)
            .alpha(if (isOffline) 0.68f else 1f)
            .shadow(elevation = 6.dp, shape = cardShape, ambientColor = Color(0x1A0B2A5B), spotColor = Color(0x1A0B2A5B))
            .clip(cardShape)
            .combinedClickable(
                onClick = onCardClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onCardLongPress()
                }
            )
            .testTag("home_tile_${device.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Baris atas: badge DEMO opsional + ilustrasi besar + tombol aksi bulat kanan atas
            Box(modifier = Modifier.fillMaxWidth()) {
                if (isDemo) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = BluePrimary.copy(alpha = 0.14f),
                        modifier = Modifier.align(Alignment.TopStart)
                    ) {
                        Text(
                            text = "DEMO",
                            style = MaterialTheme.typography.labelSmall,
                            color = BluePrimary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                DeviceIllustrationIcon(
                    type = device.type,
                    isOn = isVisualActive && !isOffline,
                    modifier = Modifier
                        .size(74.dp)
                        .align(Alignment.CenterStart)
                        .padding(top = if (isDemo) 14.dp else 4.dp)
                )

                // Tombol bulat kanan atas (min 48dp touch target)
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        when {
                            device.type == DeviceType.CAMERA && !hasOnOff -> {
                                onOpenLiveView?.invoke() ?: onCardClick()
                            }
                            device.type == DeviceType.GATE && !hasOnOff -> {
                                onQuickAction(Command.SetOpenClose(open = !(device.state.isOpen ?: false)))
                            }
                            device.type == DeviceType.DOOR_LOCK && !hasOnOff -> {
                                onQuickAction(Command.SetLock(locked = !(device.state.isLocked ?: true)))
                            }
                            hasOnOff -> {
                                onQuickAction(Command.SetPower(on = !(device.state.isOn ?: false)))
                            }
                            else -> onCardClick()
                        }
                    },
                    shape = CircleShape,
                    color = actionButtonBg,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .testTag("tile_power_${device.id}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when {
                                device.type == DeviceType.CAMERA && !hasOnOff -> Icons.Outlined.Visibility
                                device.type == DeviceType.GATE && !hasOnOff -> Icons.Outlined.DoorSliding
                                device.type == DeviceType.DOOR_LOCK && !hasOnOff -> {
                                    if (device.state.isLocked == false) Icons.Outlined.LockOpen else Icons.Outlined.Lock
                                }
                                else -> Icons.Outlined.PowerSettingsNew
                            },
                            contentDescription = when {
                                device.type == DeviceType.CAMERA && !hasOnOff -> "Lihat kamera ${device.name}"
                                device.type == DeviceType.GATE && !hasOnOff -> "Buka atau tutup ${device.name}"
                                device.type == DeviceType.DOOR_LOCK && !hasOnOff -> "Kunci atau buka ${device.name}"
                                else -> "Saklar daya ${device.name}"
                            },
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (supportsRemote && onOpenRemote != null) {
                    Surface(
                        onClick = onOpenRemote,
                        shape = RoundedCornerShape(50),
                        color = BluePrimary.copy(alpha = 0.12f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .minimumInteractiveComponentSize()
                            .testTag("tile_remote_${device.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SettingsRemote,
                                contentDescription = "Buka Remote ${device.name}",
                                tint = BluePrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Remote",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = BluePrimary
                            )
                        }
                    }
                } else if (device.type == DeviceType.CAMERA && onOpenLiveView != null) {
                    Surface(
                        onClick = onOpenLiveView,
                        shape = RoundedCornerShape(50),
                        color = BluePrimary.copy(alpha = 0.12f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .minimumInteractiveComponentSize()
                            .testTag("tile_camera_view_${device.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Visibility,
                                contentDescription = "Lihat Live View ${device.name}",
                                tint = BluePrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Lihat",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = BluePrimary
                            )
                        }
                    }
                }
            }

            // Baris bawah: Nama perangkat (kiri) + Pill status (kanan)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 6.dp)
                )

                Surface(
                    shape = RoundedCornerShape(50),
                    color = pillBg
                ) {
                    Text(
                        text = pillLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = pillTextColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

private fun resolveStatusPill(device: Device, hasOnOff: Boolean): Triple<String, Color, Color> {
    if (!device.state.isOnline) {
        return Triple("OFFLINE", PinkOfflineContainer, RedError)
    }
    return when {
        device.type == DeviceType.GATE && !hasOnOff -> {
            if (device.state.isOpen == true) {
                Triple("TERBUKA", AmberWarningContainer, AmberWarning)
            } else {
                Triple("TERTUTUP", GreenOnContainer, GreenOn)
            }
        }
        device.type == DeviceType.DOOR_LOCK && !hasOnOff -> {
            if (device.state.isLocked == false) {
                Triple("TERBUKA", AmberWarningContainer, AmberWarning)
            } else {
                Triple("TERKUNCI", GreenOnContainer, GreenOn)
            }
        }
        device.type == DeviceType.CAMERA && !hasOnOff -> {
            Triple("LIVE", GreenOn, Color.White)
        }
        device.state.isOn == true -> {
            Triple("ON", GreenOn, Color.White)
        }
        else -> {
            Triple("OFF", GrayOffContainer, GrayOff)
        }
    }
}

@Composable
fun AddDeviceDashedTileCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val cardShape = RoundedCornerShape(20.dp)

    Surface(
        onClick = onClick,
        shape = cardShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        modifier = modifier
            .fillMaxWidth()
            .height(166.dp)
            .testTag("home_add_device_tile")
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRoundRect(
                    color = borderColor,
                    cornerRadius = CornerRadius(20.dp.toPx()),
                    style = Stroke(
                        width = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f), 0f)
                    )
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "Tambah perangkat baru",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "+ Tambah Perangkat",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
