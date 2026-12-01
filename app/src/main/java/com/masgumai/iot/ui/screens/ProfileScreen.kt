package com.masgumai.iot.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Troubleshoot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.masgumai.iot.data.preferences.UserPreferences
import com.masgumai.iot.ui.components.MasGumMascot
import com.masgumai.iot.ui.theme.BluePrimary
import com.masgumai.iot.ui.theme.GreenOn

@Composable
fun ProfileScreen(
    preferences: UserPreferences,
    biometricStatusLabel: String,
    isBiometricAvailable: Boolean,
    deviceCount: Int,
    onNicknameSave: (String) -> Unit,
    onToggleDemoMode: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenVoiceSettings: () -> Unit = {},
    onOpenGreeDiagnostics: () -> Unit = {},
    onOpenCapabilities: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showNicknameDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    if (showNicknameDialog) {
        var draft by remember(preferences.localNickname) { mutableStateOf(preferences.localNickname) }
        AlertDialog(
            onDismissRequest = { showNicknameDialog = false },
            title = { Text("Ubah Nama Panggilan Lokal") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("Nama Panggilan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNicknameDialog = false
                        onNicknameSave(draft)
                    }
                ) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { showNicknameDialog = false }) { Text("Batal") }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("Tentang IoT by MasGum.Ai") },
            text = {
                Text(
                    "IoT by MasGum.Ai v1.0 (com.masgumai.iot)\n\n" +
                        "Pengendali smart home WiFi lokal tanpa cloud pihak ketiga, tanpa Google Play Services, dan tanpa iklan. Semua kredensial perangkat disimpan terenkripsi menggunakan Android Keystore."
                )
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("Tutup") }
            }
        )
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("Profil", style = MaterialTheme.typography.headlineMedium)
            }

            // Kartu profil lokal
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MasGumMascot(modifier = Modifier.size(64.dp))
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = preferences.localNickname,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "$deviceCount perangkat terpasang secara lokal",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { showNicknameDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("profile_edit_nickname")
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = "Ubah nama panggilan")
                        }
                    }
                }
            }

            // Saklar Mode Demo
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Science,
                                contentDescription = null,
                                tint = BluePrimary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Mode Demo",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Tampilkan 8 kartu contoh berbadge DEMO tanpa mengirim perintah jaringan",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = preferences.isDemoMode,
                            onCheckedChange = onToggleDemoMode,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("profile_demo_mode_switch")
                        )
                    }
                }
            }

            // Status Keamanan Biometrik
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Security,
                            contentDescription = "Status keamanan biometrik",
                            tint = if (isBiometricAvailable) GreenOn else MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Keamanan Biometrik & PIN",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = biometricStatusLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Tautan menu
            item {
                ProfileLinkRow(
                    icon = Icons.Outlined.Mic,
                    title = "Pengaturan Suara",
                    subtitle = "${preferences.voiceControlMode.labelId} • Status: ${preferences.voiceServiceStatus.stateLabel}",
                    onClick = onOpenVoiceSettings,
                    testTag = "profile_link_voice_settings"
                )
            }

            item {
                ProfileLinkRow(
                    icon = Icons.Outlined.Settings,
                    title = "Pengaturan",
                    subtitle = "Tema terang/gelap, suara, dan kredensial terenkripsi",
                    onClick = onOpenSettings,
                    testTag = "profile_link_settings"
                )
            }

            item {
                ProfileLinkRow(
                    icon = Icons.Outlined.PhoneAndroid,
                    title = "Kemampuan HP",
                    subtitle = "Cek status WiFi, mikrofon, SpeechRecognizer id-ID, & IR",
                    onClick = onOpenCapabilities,
                    testTag = "profile_link_capabilities"
                )
            }

            item {
                ProfileLinkRow(
                    icon = Icons.Outlined.Troubleshoot,
                    title = "Diagnosa AC Gree",
                    subtitle = "Uji koneksi WiFi, scan broadcast/unicast, protokol V1/V2, bind, & status",
                    onClick = onOpenGreeDiagnostics,
                    testTag = "profile_link_gree_diagnostics"
                )
            }

            item {
                ProfileLinkRow(
                    icon = Icons.Outlined.Info,
                    title = "Tentang Aplikasi",
                    subtitle = "IoT by MasGum.Ai • Versi 1.0 (100% Jaringan Lokal)",
                    onClick = { showAboutDialog = true },
                    testTag = "profile_link_about"
                )
            }
        }
    }
}

@Composable
private fun ProfileLinkRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = BluePrimary)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
