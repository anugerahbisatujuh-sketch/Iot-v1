package com.masgumai.iot.ui.screens

import android.os.Build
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.masgumai.iot.data.preferences.ThemeMode
import com.masgumai.iot.data.preferences.UserPreferences

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    storedCredentialCount: Int,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onVoiceFeedbackChange: (Boolean) -> Unit,
    onUseHardwareVolumeForTvRemoteChange: (Boolean) -> Unit,
    onRequireBiometricForCctvChange: (Boolean) -> Unit = {},
    onBlockCctvScreenshotsChange: (Boolean) -> Unit = {},
    onClearCredentials: () -> Unit,
    onOpenCapabilities: () -> Unit,
    onOpenVoiceSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var confirmClearCreds by remember { mutableStateOf(false) }

    if (confirmClearCreds) {
        AlertDialog(
            onDismissRequest = { confirmClearCreds = false },
            title = { Text("Hapus Kredensial Tersimpan?") },
            text = {
                Text("Semua client-key TV, kunci AES AC, dan token perangkat akan dihapus dari Android Keystore. Anda perlu pairing ulang perangkat yang terdampak.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClearCreds = false
                        onClearCredentials()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Hapus Semua")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCreds = false }) { Text("Batal") }
            }
        )
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text("Pengaturan", style = MaterialTheme.typography.headlineMedium)
            }

            item {
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Tampilan Aplikasi", style = MaterialTheme.typography.titleLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = preferences.themeMode == mode,
                                    onClick = { onThemeModeChange(mode) },
                                    label = { Text(mode.labelId) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                            }
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Warna Dinamis Material You", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "Sesuaikan palet warna dengan wallpaper Android 12+",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = preferences.useDynamicColor,
                                    onCheckedChange = onDynamicColorChange,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Umpan Balik Perintah Suara", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Tampilkan ringkasan teks hasil interpretasi perintah suara",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.voiceFeedbackEnabled,
                                onCheckedChange = onVoiceFeedbackChange,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Tombol Volume HP untuk Remote TV", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Atur volume TV dengan tombol volume fisik HP saat layar Remote terbuka",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.useHardwareVolumeForTvRemote,
                                onCheckedChange = onUseHardwareVolumeForTvRemoteChange,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_hardware_volume_switch")
                            )
                        }
                    }
                }
            }

            item {
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Keamanan & Kredensial Lokal", style = MaterialTheme.typography.titleLarge)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Kunci tampilan CCTV dengan biometrik", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Minta sidik jari, wajah, atau PIN perangkat sebelum membuka Live View kamera",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.requireBiometricForCctv,
                                onCheckedChange = onRequireBiometricForCctvChange,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_cctv_biometric_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Blokir screenshot saat Live View CCTV", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Aktifkan FLAG_SECURE untuk mencegah tangkapan dan rekaman layar di tampilan kamera",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.blockCctvScreenshots,
                                onCheckedChange = onBlockCctvScreenshotsChange,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_cctv_flag_secure_switch")
                            )
                        }

                        Text(
                            text = "Tersimpan $storedCredentialCount entri kredensial terenkripsi (EncryptedSharedPreferences + Android Keystore AES-256).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { confirmClearCreds = true },
                            enabled = storedCredentialCount > 0,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("clear_credentials_button")
                        ) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Hapus Semua Kredensial Tersimpan")
                        }
                    }
                }
            }

            item {
                ElevatedCard(
                    onClick = onOpenVoiceSettings,
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_open_voice_settings")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Mic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pengaturan Suara (Manual & 24 Jam)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${preferences.voiceControlMode.labelId} • Layanan: ${preferences.voiceServiceStatus.stateLabel}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                ElevatedCard(
                    onClick = onOpenCapabilities,
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_open_capabilities")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhoneAndroid,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Kemampuan HP & Diagnostik", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Periksa WiFi, mikrofon, SpeechRecognizer id-ID, suara offline, biometrik, dan pemancar IR.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.PrivacyTip, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Privasi 100% Jaringan Lokal", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "IoT by MasGum.Ai berkomunikasi langsung dengan perangkat smart home di jaringan WiFi lokal Anda. Tidak ada server cloud pihak ketiga, tidak ada analitik, dan tidak ada iklan.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Versi 1.0 • Package com.masgumai.iot",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
