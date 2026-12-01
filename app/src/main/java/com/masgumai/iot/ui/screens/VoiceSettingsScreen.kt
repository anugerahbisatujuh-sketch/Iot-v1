package com.masgumai.iot.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.masgumai.iot.data.preferences.UserPreferences
import com.masgumai.iot.data.preferences.VoiceControlMode
import com.masgumai.iot.ui.theme.AmberWarning
import com.masgumai.iot.ui.theme.BluePrimary
import com.masgumai.iot.ui.theme.GreenOn
import com.masgumai.iot.ui.theme.GreenOnContainer
import com.masgumai.iot.ui.viewmodel.OfflineVoiceMissingDialogState
import com.masgumai.iot.ui.viewmodel.WakeWordTestUiState
import com.masgumai.iot.ui.viewmodel.WakeWordTrainUiState
import com.masgumai.iot.voice.VoiceConditionEvaluator

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceSettingsScreen(
    preferences: UserPreferences,
    testState: WakeWordTestUiState,
    trainState: WakeWordTrainUiState,
    onActivate24hVoice: () -> Unit,
    onSwitchToManualVoice: () -> Unit,
    onPauseVoice24h: (Int) -> Unit,
    onResumeVoice24h: () -> Unit,
    onAddAlias: (String) -> Unit,
    onRemoveAlias: (String) -> Unit,
    onResetAliases: () -> Unit,
    onToggleTest: () -> Unit,
    onStopTest: () -> Unit,
    onOpenTraining: () -> Unit,
    onCaptureTrainingSample: () -> Unit,
    onFinishTraining: () -> Unit,
    onCancelTraining: () -> Unit,
    onBeepChange: (Boolean) -> Unit,
    onVibrateChange: (Boolean) -> Unit,
    onTtsChange: (Boolean) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onChargingOnlyChange: (Boolean) -> Unit,
    onScheduleChange: (Boolean, Int, Int) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var aliasDraft by remember { mutableStateOf("") }
    var showScheduleDialog by remember { mutableStateOf(false) }

    val powerManager = remember(context) {
        context.getSystemService(PowerManager::class.java)
    }
    var batteryExempt by remember {
        mutableStateOf(powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true)
    }

    val batteryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        batteryExempt = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            onActivate24hVoice()
        } else {
            onNotify("Izin mikrofon diperlukan untuk mengaktifkan Mode Suara 24 Jam.")
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onStopTest()
        }
    }

    if (trainState.isVisible) {
        WakeWordTrainingDialog(
            trainState = trainState,
            onCaptureNext = onCaptureTrainingSample,
            onSave = onFinishTraining,
            onCancel = onCancelTraining
        )
    }

    if (showScheduleDialog) {
        VoiceSchedulePickerDialog(
            initialStartMinutes = preferences.voiceScheduleStartMinutes,
            initialEndMinutes = preferences.voiceScheduleEndMinutes,
            onConfirm = { startMin, endMin ->
                showScheduleDialog = false
                onScheduleChange(true, startMin, endMin)
            },
            onDismiss = { showScheduleDialog = false }
        )
    }

    val is24h = preferences.voiceControlMode == VoiceControlMode.ALWAYS_ON_24H
    val isPaused = is24h && preferences.voicePausedUntilMillis > System.currentTimeMillis()
    val rmsNormalized by animateFloatAsState(
        targetValue = ((testState.rmsDb + 2f) / 12f).coerceIn(0.05f, 1f),
        label = "rms_level"
    )

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Pemilih Mode Kendali Suara
            item {
                ElevatedCard(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Mode Kendali Suara",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        VoiceModeRadioCard(
                            title = "Mode Manual (Default)",
                            subtitle = "Tidak ada mikrofon di latar belakang. Bicara via tombol mikrofon, Quick Settings Tile, atau pintasan \"Bicara\".",
                            icon = Icons.Outlined.TouchApp,
                            selected = !is24h,
                            onClick = onSwitchToManualVoice,
                            testTag = "voice_settings_mode_manual"
                        )
                        VoiceModeRadioCard(
                            title = "Suara 24 Jam (\"Halo MasGum\")",
                            subtitle = "Layanan latar depan aktif mendengarkan kata pemicu secara on-device (offline id-ID).",
                            icon = Icons.Outlined.Hearing,
                            selected = is24h,
                            onClick = {
                                val perms = buildList {
                                    add(Manifest.permission.RECORD_AUDIO)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        add(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                                permissionLauncher.launch(perms.toTypedArray())
                            },
                            testTag = "voice_settings_mode_24h"
                        )
                    }
                }
            }

            // 2. Status Layanan & Jeda Cepat
            item {
                ElevatedCard(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PowerSettingsNew,
                                contentDescription = null,
                                tint = if (preferences.voiceServiceStatus.isRunning && !isPaused) GreenOn else AmberWarning
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Status Layanan: ${preferences.voiceServiceStatus.stateLabel}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("voice_service_status_label")
                                )
                                Text(
                                    text = preferences.voiceServiceStatus.lastReason,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (is24h) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (isPaused) {
                                    Button(
                                        onClick = onResumeVoice24h,
                                        colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("voice_settings_resume_button")
                                    ) {
                                        Text("Lanjutkan Sekarang")
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { onPauseVoice24h(15) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("voice_settings_pause_15m")
                                    ) {
                                        Text("Jeda 15 Menit")
                                    }
                                    OutlinedButton(
                                        onClick = { onPauseVoice24h(60) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("voice_settings_pause_1h")
                                    ) {
                                        Text("Jeda 1 Jam")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Uji Kata Pemicu (Live Transkrip + Meter Suara + Hitungan Deteksi)
            item {
                ElevatedCard(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.GraphicEq, contentDescription = null, tint = BluePrimary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Uji Kata Pemicu",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = GreenOnContainer
                            ) {
                                Text(
                                    text = "Terdeteksi: ${testState.detectionCount}x",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = GreenOn,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = testState.statusMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        LinearProgressIndicator(
                            progress = { if (testState.isTesting) rmsNormalized else 0f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp),
                            color = BluePrimary
                        )

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (testState.liveTranscript.isBlank()) {
                                    "Transkrip langsung akan muncul di sini..."
                                } else {
                                    "\"${testState.liveTranscript}\""
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }

                        Button(
                            onClick = onToggleTest,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (testState.isTesting) AmberWarning else BluePrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("voice_test_wakeword_button")
                        ) {
                            Icon(Icons.Outlined.Mic, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (testState.isTesting) "Hentikan Uji Kata Pemicu" else "Uji Kata Pemicu Sekarang")
                        }
                    }
                }
            }

            // 4. Alias Kata Pemicu & Latih 5x
            item {
                ElevatedCard(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Kata Pemicu & Alias",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Bawaan mendukung variasi ejaan seperti \"halo masgum\", \"hallo mas gum\", \"halo mas gam\", dan \"hello masgum\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            preferences.wakeWordAliases.forEach { alias ->
                                InputChip(
                                    selected = true,
                                    onClick = {},
                                    label = { Text(alias) },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { onRemoveAlias(alias) },
                                            modifier = Modifier.size(20.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "Hapus alias $alias",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = aliasDraft,
                                onValueChange = { aliasDraft = it },
                                label = { Text("Tambah alias (mis. hai masgum)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                onClick = {
                                    onAddAlias(aliasDraft)
                                    aliasDraft = ""
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("Tambah")
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onOpenTraining,
                                colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("voice_train_wakeword_button")
                            ) {
                                Icon(Icons.Outlined.RecordVoiceOver, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Latih Kata Pemicu (5x)")
                            }
                            OutlinedButton(
                                onClick = onResetAliases,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("Reset")
                            }
                        }
                    }
                }
            }

            // 5. Efek Saat Pemicu Terdeteksi & Jawaban TTS
            item {
                ElevatedCard(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Efek & Umpan Balik Suara",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        VoiceToggleRow(
                            title = "Nada pendek saat 'Halo MasGum' terdeteksi",
                            subtitle = "Bunyikan nada konfirmasi singkat sebelum membuka jendela perintah 7 detik",
                            checked = preferences.voiceBeepEnabled,
                            onCheckedChange = onBeepChange
                        )
                        VoiceToggleRow(
                            title = "Getar singkat saat kata pemicu terdeteksi",
                            subtitle = "Berikan getaran halus 60ms sebagai penanda siap menerima perintah",
                            checked = preferences.voiceVibrateEnabled,
                            onCheckedChange = onVibrateChange
                        )
                        VoiceToggleRow(
                            title = "Jawaban suara TTS (Bahasa Indonesia)",
                            subtitle = "Ucapkan konfirmasi singkat seperti \"Baik, AC dimatikan\" jika paket suara TTS tersedia",
                            checked = preferences.voiceTtsResponseEnabled,
                            onCheckedChange = onTtsChange
                        )
                    }
                }
            }

            // 6. Opsi Hemat Daya (Semua NONAKTIF secara default)
            item {
                ElevatedCard(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Opsi Hemat Daya (Opsional)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Semua opsi di bawah ini mati secara bawaan agar Mode Suara 24 Jam benar-benar aktif penuh.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        VoiceToggleRow(
                            title = "Hanya dengarkan saat terhubung WiFi",
                            subtitle = "Menjeda pendengar latar otomatis saat keluar dari jaringan WiFi",
                            checked = preferences.voiceOnlyOnWifi,
                            onCheckedChange = onWifiOnlyChange
                        )
                        VoiceToggleRow(
                            title = "Hanya dengarkan saat mengisi daya",
                            subtitle = "Cocok untuk HP yang selalu dicolokkan di meja/dinding ruang tamu",
                            checked = preferences.voiceOnlyWhileCharging,
                            onCheckedChange = onChargingOnlyChange
                        )
                        VoiceToggleRow(
                            title = "Jadwal aktif otomatis",
                            subtitle = if (preferences.voiceScheduleEnabled) {
                                "Aktif pukul ${VoiceConditionEvaluator.formatMinutes(preferences.voiceScheduleStartMinutes)} – ${VoiceConditionEvaluator.formatMinutes(preferences.voiceScheduleEndMinutes)}"
                            } else {
                                "Nonaktif (mendengarkan sepanjang hari)"
                            },
                            checked = preferences.voiceScheduleEnabled,
                            onCheckedChange = { enabled ->
                                onScheduleChange(
                                    enabled,
                                    preferences.voiceScheduleStartMinutes,
                                    preferences.voiceScheduleEndMinutes
                                )
                            }
                        )
                        if (preferences.voiceScheduleEnabled) {
                            OutlinedButton(
                                onClick = { showScheduleDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Outlined.Schedule, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    "Ubah Jam Aktif (${VoiceConditionEvaluator.formatMinutes(preferences.voiceScheduleStartMinutes)} – ${VoiceConditionEvaluator.formatMinutes(preferences.voiceScheduleEndMinutes)})"
                                )
                            }
                        }
                    }
                }
            }

            // 7. Panduan Baterai & Samsung One UI
            item {
                ElevatedCard(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.BatterySaver,
                                contentDescription = null,
                                tint = if (batteryExempt) GreenOn else BluePrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Panduan Baterai & Samsung One UI",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(
                            text = if (batteryExempt) {
                                "Status: Aplikasi sudah dikecualikan dari optimasi baterai sistem."
                            } else {
                                "Status: Optimasi baterai masih aktif. Agar Mode Suara 24 Jam tidak dimatikan sistem, izinkan pengecualian baterai."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (batteryExempt) GreenOn else MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Button(
                            onClick = {
                                val reqIntent = Intent(
                                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:${context.packageName}")
                                )
                                runCatching { batteryLauncher.launch(reqIntent) }.onFailure {
                                    runCatching {
                                        batteryLauncher.launch(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                    }.onFailure {
                                        onNotify("Buka Pengaturan Baterai HP untuk mengecualikan aplikasi ini.")
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("voice_battery_exempt_button")
                        ) {
                            Icon(
                                imageVector = if (batteryExempt) Icons.Outlined.CheckCircle else Icons.Outlined.NotificationsActive,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (batteryExempt) "Periksa Status Optimasi Baterai" else "Abaikan Optimasi Baterai")
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Khusus Pengguna Samsung One UI:",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "1. Buka Pengaturan > Baterai > Batas penggunaan di latar belakang > Aplikasi yang tidak pernah tidur, lalu tambahkan IoT by MasGum.Ai.\n" +
                                        "2. Matikan opsi \"Hentikan aplikasi yang tidak terpakai\" (Put unused apps to sleep) agar layanan mikrofon latar tetap stabil.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 8. Ringkasan Privasi & Keamanan Suara Latar
            item {
                ElevatedCard(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, tint = BluePrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Privasi & Keamanan Suara",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "• Pengenalan Mode Suara 24 Jam hanya berjalan secara on-device (offline) menggunakan paket Bahasa Indonesia di HP.\n" +
                                "• Rekaman audio tidak pernah disimpan ke file dan tidak pernah dikirim ke server cloud.\n" +
                                "• Perintah sensitif (buka gerbang, buka kunci pintu, lihat CCTV) tidak pernah dijalankan otomatis di latar belakang — sistem hanya mengirim notifikasi untuk verifikasi biometrik/PIN.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
fun OfflineVoiceMissingDialog(
    state: OfflineVoiceMissingDialogState,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Paket Suara Offline Indonesia Belum Siap") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(state.reason)
                Text(
                    text = "Demi privasi 100%, Mode Suara 24 Jam tidak memakai pengenalan suara berbasis server/internet. Unduh paket Bahasa Indonesia (id-ID) offline di Pengaturan Bahasa / Layanan Ucapan Google, atau tetap gunakan Mode Manual.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)
            ) {
                Text("Tetap di Mode Manual")
            }
        },
        dismissButton = {
            if (state.needsPackDownload) {
                TextButton(
                    onClick = {
                        val voiceIntent = Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
                        runCatching { context.startActivity(voiceIntent) }.onFailure {
                            runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                        }
                    }
                ) {
                    Text("Buka Pengaturan Suara")
                }
            }
        }
    )
}

@Composable
private fun VoiceModeRadioCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) BluePrimary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) BluePrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) BluePrimary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RadioButton(selected = selected, onClick = onClick)
        }
    }
}

@Composable
private fun VoiceToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.minimumInteractiveComponentSize()
        )
    }
}

@Composable
private fun WakeWordTrainingDialog(
    trainState: WakeWordTrainUiState,
    onCaptureNext: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    val count = trainState.capturedSamples.size
    val isComplete = count >= trainState.totalSteps
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Latih Kata Pemicu ($count/${trainState.totalSteps})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LinearProgressIndicator(
                    progress = { count.toFloat() / trainState.totalSteps.toFloat() },
                    modifier = Modifier.fillMaxWidth(),
                    color = BluePrimary
                )
                Text(trainState.statusMessage, style = MaterialTheme.typography.bodyMedium)
                if (trainState.capturedSamples.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            trainState.capturedSamples.forEachIndexed { idx, sample ->
                                Text(
                                    text = "${idx + 1}. \"$sample\"",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (isComplete) {
                Button(
                    onClick = onSave,
                    colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)
                ) {
                    Text("Simpan Alias")
                }
            } else {
                Button(
                    onClick = onCaptureNext,
                    enabled = !trainState.isCapturing,
                    colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)
                ) {
                    Text(if (trainState.isCapturing) "Mendengarkan..." else "Rekam Ucapan ${count + 1}")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Batal") }
        }
    )
}

@Composable
private fun VoiceSchedulePickerDialog(
    initialStartMinutes: Int,
    initialEndMinutes: Int,
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var startHour by remember { mutableIntStateOf((initialStartMinutes / 60).coerceIn(0, 23)) }
    var endHour by remember { mutableIntStateOf((initialEndMinutes / 60).coerceIn(0, 23)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Atur Jadwal Aktif Suara") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Pilih jam mulai dan jam selesai mendengarkan 'Halo MasGum':",
                    style = MaterialTheme.typography.bodyMedium
                )
                HourAdjustRow(
                    label = "Jam Mulai",
                    hour = startHour,
                    onMinus = { startHour = (startHour + 23) % 24 },
                    onPlus = { startHour = (startHour + 1) % 24 }
                )
                HourAdjustRow(
                    label = "Jam Selesai",
                    hour = endHour,
                    onMinus = { endHour = (endHour + 23) % 24 },
                    onPlus = { endHour = (endHour + 1) % 24 }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(startHour * 60, endHour * 60) },
                colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)
            ) {
                Text("Simpan Jadwal")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun HourAdjustRow(
    label: String,
    hour: Int,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = onMinus) { Text("-") }
            Text(
                text = "%02d:00".format(hour),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            OutlinedButton(onClick = onPlus) { Text("+") }
        }
    }
}
