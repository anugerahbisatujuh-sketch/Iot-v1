package com.masgumai.iot.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.masgumai.iot.core.model.Capability
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.Room
import com.masgumai.iot.core.model.Scene
import com.masgumai.iot.core.model.SceneAction
import com.masgumai.iot.ui.components.roomIconFor
import com.masgumai.iot.ui.theme.AmberGlow
import java.util.UUID

@Composable
fun RoomsScenesScreen(
    rooms: List<Room>,
    devices: List<Device>,
    scenes: List<Scene>,
    onSaveRoom: (name: String, iconName: String) -> Unit,
    onDeleteRoom: (String) -> Unit,
    onSaveScene: (Scene) -> Unit,
    onDeleteScene: (String) -> Unit,
    onTriggerScene: (Scene) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddRoomDialog by remember { mutableStateOf(false) }
    var showAddSceneDialog by remember { mutableStateOf(false) }

    if (showAddRoomDialog) {
        AddRoomDialog(
            onSave = { name, icon ->
                onSaveRoom(name, icon)
                showAddRoomDialog = false
            },
            onDismiss = { showAddRoomDialog = false }
        )
    }

    if (showAddSceneDialog) {
        AddSceneDialog(
            devices = devices,
            onSave = { scene ->
                onSaveScene(scene)
                showAddSceneDialog = false
            },
            onDismiss = { showAddSceneDialog = false }
        )
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Bagian Ruangan
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Ruangan", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = "Kelompokkan perangkat berdasarkan lokasi di rumah",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = { showAddRoomDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("add_room_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Ruangan")
                    }
                }
            }

            items(rooms, key = { it.id }) { room ->
                val count = devices.count { it.roomId == room.id }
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
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = roomIconFor(room.iconName),
                            contentDescription = room.name,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(room.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "$count perangkat",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onDeleteRoom(room.id) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Hapus ruangan ${room.name}",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // Bagian Scene
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Scene", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = "Satu tombol menjalankan beberapa perintah sekaligus",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = { showAddSceneDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("add_scene_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Scene")
                    }
                }
            }

            if (scenes.isEmpty()) {
                item {
                    ElevatedCard(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Belum Ada Scene",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Buat scene seperti \"Pergi\" untuk mematikan semua AC dan TV sekaligus dengan satu ketukan.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(scenes, key = { it.id }) { scene ->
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
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = scene.name,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(scene.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${scene.actions.size} aksi perangkat${if (scene.description.isNotBlank()) " • ${scene.description}" else ""}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FilledTonalButton(
                                onClick = { onTriggerScene(scene) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Jalankan")
                            }
                            IconButton(
                                onClick = { onDeleteScene(scene.id) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Hapus scene ${scene.name}",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            // Bagian Model Otomasi Masa Depan
            item {
                Spacer(modifier = Modifier.height(6.dp))
                ElevatedCard(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = AmberGlow
                        )
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Otomasi (Jadwal & Pemicu)", style = MaterialTheme.typography.titleMedium)
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = AmberGlow.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "Segera hadir",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AmberGlow,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Skema database AutomationRule (jadwal waktu & pemicu status perangkat) sudah dirancang di Room untuk pembaruan berikutnya.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddRoomDialog(
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var selectedIcon by remember { mutableStateOf("weekend") }
    val iconChoices = listOf(
        "weekend" to "Ruang Tamu",
        "bed" to "Kamar",
        "kitchen" to "Dapur",
        "garage" to "Garasi",
        "meeting_room" to "Lainnya"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Ruangan Baru") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Ruangan") },
                    placeholder = { Text("Contoh: Kamar Utama") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Ikon Ruangan", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    iconChoices.forEach { (key, label) ->
                        FilterChip(
                            selected = selectedIcon == key,
                            onClick = { selectedIcon = key },
                            leadingIcon = {
                                Icon(
                                    imageVector = roomIconFor(key),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            label = { Text(label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, selectedIcon) },
                enabled = name.isNotBlank()
            ) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddSceneDialog(
    devices: List<Device>,
    onSave: (Scene) -> Unit,
    onDismiss: () -> Unit
) {
    var sceneName by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    val selectedCommands = remember { mutableStateMapOf<String, Command>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Buat Scene Baru") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = sceneName,
                    onValueChange = { sceneName = it },
                    label = { Text("Nama Scene") },
                    placeholder = { Text("Contoh: Pergi / Tidur") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Keterangan (opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (devices.isEmpty()) {
                    Text(
                        text = "Tambahkan perangkat terlebih dahulu untuk memilih aksi scene.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text("Pilih Aksi Perangkat", style = MaterialTheme.typography.labelLarge)
                    devices.forEach { device ->
                        val options = availableSceneCommands(device)
                        if (options.isNotEmpty()) {
                            val checked = selectedCommands.containsKey(device.id)
                            val chosen = selectedCommands[device.id] ?: options.first()
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { isChecked ->
                                            if (isChecked) {
                                                selectedCommands[device.id] = chosen
                                            } else {
                                                selectedCommands.remove(device.id)
                                            }
                                        }
                                    )
                                    Text(device.name, style = MaterialTheme.typography.bodyLarge)
                                }
                                if (checked) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(start = 12.dp)
                                    ) {
                                        options.forEach { cmd ->
                                            FilterChip(
                                                selected = chosen == cmd,
                                                onClick = { selectedCommands[device.id] = cmd },
                                                label = { Text(cmd.describeId()) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val actions = selectedCommands.entries.mapIndexed { idx, (devId, cmd) ->
                        SceneAction(
                            id = "act_${UUID.randomUUID().toString().take(8)}",
                            deviceId = devId,
                            command = cmd,
                            orderIndex = idx
                        )
                    }
                    onSave(
                        Scene(
                            id = "scene_${UUID.randomUUID().toString().take(8)}",
                            name = sceneName.trim(),
                            description = description.trim(),
                            actions = actions
                        )
                    )
                },
                enabled = sceneName.isNotBlank() && selectedCommands.isNotEmpty()
            ) {
                Text("Simpan Scene")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

private fun availableSceneCommands(device: Device): List<Command> = buildList {
    device.capabilities.forEach { cap ->
        when (cap) {
            Capability.OnOff -> {
                add(Command.SetPower(false))
                add(Command.SetPower(true))
            }
            Capability.LockUnlock -> {
                add(Command.SetLock(true))
                add(Command.SetLock(false))
            }
            Capability.OpenClose -> {
                add(Command.SetOpenClose(false))
                add(Command.SetOpenClose(true))
            }
            is Capability.Temperature -> {
                add(Command.SetTemperature(24))
            }
            is Capability.VacuumControl -> {
                add(Command.VacuumStart)
                add(Command.VacuumDock)
            }
            else -> Unit
        }
    }
}
