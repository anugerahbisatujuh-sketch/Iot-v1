package com.masgumai.iot.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.masgumai.iot.core.system.CapabilityItemStatus
import com.masgumai.iot.core.system.PhoneCapabilitiesSnapshot
import com.masgumai.iot.ui.components.MicrophoneRationaleDialog
import com.masgumai.iot.ui.theme.AmberGlow
import com.masgumai.iot.ui.theme.EmeraldOnline

@Composable
fun CapabilitiesScreen(
    snapshot: PhoneCapabilitiesSnapshot,
    isInitialOnboarding: Boolean,
    onRefresh: () -> Unit,
    onContinueToHome: () -> Unit,
    onPermissionResultMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showMicRationale by remember { mutableStateOf(false) }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefresh()
        if (granted) {
            onPermissionResultMessage("Izin mikrofon diberikan. Kontrol suara Bahasa Indonesia siap digunakan.")
        } else {
            onPermissionResultMessage("Izin mikrofon ditolak. Kontrol perangkat via tombol layar tetap berfungsi penuh.")
        }
    }

    if (showMicRationale) {
        MicrophoneRationaleDialog(
            onGrantClick = {
                showMicRationale = false
                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            onDismiss = { showMicRationale = false }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    )
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.PhoneAndroid,
                                        contentDescription = "Kemampuan Perangkat",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Kemampuan HP",
                                    style = MaterialTheme.typography.headlineMedium
                                )
                                Text(
                                    text = "IoT by MasGum.Ai • Lokal WiFi Smart Home",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Pemeriksaan perangkat keras dan izin sistem untuk memastikan semua fitur berjalan stabil tanpa Google Play Services. Fitur yang tidak tersedia akan dinonaktifkan dengan aman.",
                            style = MaterialTheme.typography.bodyMedium
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = onRefresh,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("capabilities_refresh_button")
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Periksa Ulang")
                            }

                            if (snapshot.hasMicrophoneHardware && !snapshot.hasRecordAudioPermission) {
                                FilledTonalButton(
                                    onClick = { showMicRationale = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("capabilities_mic_button")
                                ) {
                                    Icon(Icons.Outlined.Mic, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Izinkan Suara")
                                }
                            }
                        }
                    }
                }
            }

            items(snapshot.items, key = { it.id }) { item ->
                CapabilityStatusCard(item)
            }

            if (isInitialOnboarding) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = onContinueToHome,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("capabilities_continue_button")
                    ) {
                        Text("Masuk ke Beranda IoT by MasGum.Ai")
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun CapabilityStatusCard(item: CapabilityItemStatus) {
    val statusColor = when {
        item.isSupported -> EmeraldOnline
        item.isOptional -> AmberGlow
        else -> MaterialTheme.colorScheme.error
    }
    val statusIcon = when {
        item.isSupported -> Icons.Outlined.CheckCircle
        item.isOptional -> Icons.Outlined.Info
        else -> Icons.Outlined.WarningAmber
    }

    ElevatedCard(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = statusIcon,
                contentDescription = item.valueText,
                tint = statusColor,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = item.valueText,
                    style = MaterialTheme.typography.labelLarge,
                    color = statusColor
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = item.explanation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
