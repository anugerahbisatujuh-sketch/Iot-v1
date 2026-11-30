package com.masgumai.iot.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.masgumai.iot.ui.theme.BluePrimary
import com.masgumai.iot.ui.theme.BluePrimaryDark
import com.masgumai.iot.ui.theme.BlueSkyAccent
import com.masgumai.iot.ui.theme.GreenOn
import com.masgumai.iot.ui.theme.RedError
import com.masgumai.iot.ui.viewmodel.VoiceSheetUiState
import com.masgumai.iot.voice.SpeechUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceCommandBottomSheet(
    sheetStateData: VoiceSheetUiState,
    speechState: SpeechUiState,
    voiceSupported: Boolean,
    hasMicPermission: Boolean,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onSubmitTextCommand: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val modalState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isListening = speechState is SpeechUiState.Listening || speechState is SpeechUiState.Partial
    var manualVoiceText by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = modalState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (sheetStateData.showFirstTimeHint) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = BluePrimary.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = "Cukup dengan perintah suara...",
                        style = MaterialTheme.typography.labelLarge,
                        color = BluePrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            // Animasi gelombang suara
            VoiceWaveformAnimation(isActive = isListening)

            // Gelembung teks hasil pengenalan suara
            val bubbleText = when {
                speechState is SpeechUiState.Partial -> "\"${speechState.text}\""
                !sheetStateData.recognizedTranscript.isNullOrBlank() -> "\"${sheetStateData.recognizedTranscript}\""
                speechState is SpeechUiState.Error -> speechState.message
                !voiceSupported -> "SpeechRecognizer (id-ID) tidak tersedia di perangkat ini. Anda tetap bisa mengetik perintah di bawah."
                !hasMicPermission -> "Izinkan mikrofon untuk mendengarkan perintah suara Bahasa Indonesia."
                isListening -> "Mendengarkan... coba ucapkan: \"Matikan AC, dan nyalakan Lampu!\""
                else -> "Tekan tombol mikrofon atau ketik perintah majemuk."
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (speechState is SpeechUiState.Error) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = bubbleText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (speechState is SpeechUiState.Error) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.padding(16.dp)
                )
            }

            // Daftar hasil eksekusi setiap perintah (majemuk)
            if (sheetStateData.stepOutcomes.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sheetStateData.stepOutcomes.forEach { step ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (step.isSuccess) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (step.isSuccess) GreenOn else RedError
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = step.deviceName?.let { "$it • ${step.commandText}" } ?: step.commandText,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Text(
                                        text = step.statusText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Tombol kontrol mikrofon
            Button(
                onClick = {
                    when {
                        !voiceSupported -> Unit
                        !hasMicPermission -> onRequestMicPermission()
                        isListening -> onStopListening()
                        else -> onStartListening()
                    }
                },
                enabled = voiceSupported,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isListening) RedError else BluePrimary
                ),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("voice_sheet_mic_button")
            ) {
                Icon(
                    imageVector = when {
                        !voiceSupported -> Icons.Outlined.MicOff
                        isListening -> Icons.Outlined.Stop
                        else -> Icons.Outlined.Mic
                    },
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        !voiceSupported -> "Mikrofon Sistem Tidak Tersedia"
                        !hasMicPermission -> "Izinkan Mikrofon"
                        isListening -> "Hentikan Rekaman"
                        else -> "Ucapkan Perintah"
                    }
                )
            }

            // Input teks cadangan bila SpeechRecognizer tidak tersedia atau untuk uji cepat
            OutlinedTextField(
                value = manualVoiceText,
                onValueChange = { manualVoiceText = it },
                label = { Text("Atau ketik perintah suara") },
                placeholder = { Text("Contoh: Matikan AC dan nyalakan Lampu") },
                singleLine = true,
                trailingIcon = {
                    IconButton(
                        onClick = {
                            if (manualVoiceText.isNotBlank()) {
                                onSubmitTextCommand(manualVoiceText)
                                manualVoiceText = ""
                            }
                        },
                        enabled = manualVoiceText.isNotBlank()
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Jalankan perintah teks")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun VoiceWaveformAnimation(isActive: Boolean) {
    val transition = rememberInfiniteTransition(label = "voiceWave")
    val bars = listOf(0, 150, 300, 100, 250, 400, 200)

    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(48.dp)
    ) {
        bars.forEachIndexed { index, delayMs ->
            val factor by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = if (isActive) 1f else 0.30f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 480 + index * 40, delayMillis = delayMs),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "bar_$index"
            )
            Box(
                modifier = Modifier
                    .width(7.dp)
                    .height((44 * factor).dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(listOf(BlueSkyAccent, BluePrimary, BluePrimaryDark))
                    )
            )
        }
    }
}
