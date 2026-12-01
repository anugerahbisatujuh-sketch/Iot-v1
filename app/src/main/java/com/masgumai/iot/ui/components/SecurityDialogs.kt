package com.masgumai.iot.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.Room
import com.masgumai.iot.ui.viewmodel.PendingSecurityAction

@Composable
fun SecurityConfirmationDialog(
    pending: PendingSecurityAction,
    onConfirmWithBiometric: () -> Unit,
    onDismiss: () -> Unit
) {
    val description = when (pending) {
        is PendingSecurityAction.DeviceCommand ->
            "Perintah \"${pending.command.describeId()}\" pada perangkat \"${pending.device.name}\" (sumber: ${pending.sourceLabel}) memerlukan konfirmasi keamanan dan verifikasi biometrik atau PIN perangkat."
        is PendingSecurityAction.SceneExecution ->
            "Scene \"${pending.scene.name}\" berisi aksi sensitif (seperti membuka gerbang atau kunci pintu). Lanjutkan dengan verifikasi biometrik/PIN perangkat?"
        is PendingSecurityAction.OpenCameraLiveView ->
            "Tampilan Live View CCTV \"${pending.device.name}\" dilindungi. Verifikasi sidik jari, wajah, atau PIN perangkat untuk melanjutkan."
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary
            )
        },
        title = { Text("Konfirmasi Keamanan Diperlukan") },
        text = { Text(description) },
        confirmButton = {
            Button(
                onClick = onConfirmWithBiometric,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                modifier = Modifier.testTag("security_confirm_button")
            ) {
                Text("Verifikasi & Jalankan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun MicrophoneRationaleDialog(
    onGrantClick: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Mic, contentDescription = null) },
        title = { Text("Izin Mikrofon Diperlukan") },
        text = {
            Text(
                "IoT by MasGum.Ai menggunakan SpeechRecognizer bawaan Android (id-ID) untuk mengenali perintah suara Anda secara lokal. Audio tidak dikirim ke server kami. Jika ditolak, semua tombol kontrol layar tetap berjalan normal."
            )
        },
        confirmButton = {
            Button(onClick = onGrantClick) {
                Text("Izinkan Mikrofon")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Nanti Saja")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditDeviceDialog(
    device: Device,
    rooms: List<Room>,
    onSave: (name: String, roomId: String?, aliasesCsv: String, macAddress: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(device.id) { mutableStateOf(device.name) }
    var selectedRoomId by remember(device.id) { mutableStateOf(device.roomId) }
    var aliasesText by remember(device.id) { mutableStateOf(device.aliases.joinToString(", ")) }
    var macText by remember(device.id) { mutableStateOf(device.macAddress.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ubah Detail Perangkat") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Perangkat") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = aliasesText,
                    onValueChange = { aliasesText = it },
                    label = { Text("Alias Perintah Suara (pisahkan koma)") },
                    placeholder = { Text("Contoh: AC kamar, pendingin utama") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = macText,
                    onValueChange = { macText = it },
                    label = { Text("Alamat MAC (untuk Wake-on-LAN)") },
                    placeholder = { Text("AA:BB:CC:DD:EE:FF") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (rooms.isNotEmpty()) {
                    Text("Pilih Ruangan", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedRoomId == null,
                            onClick = { selectedRoomId = null },
                            label = { Text("Tanpa Ruangan") }
                        )
                        rooms.forEach { room ->
                            FilterChip(
                                selected = selectedRoomId == room.id,
                                onClick = { selectedRoomId = room.id },
                                label = { Text(room.name) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(name, selectedRoomId, aliasesText, macText)
                }
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
