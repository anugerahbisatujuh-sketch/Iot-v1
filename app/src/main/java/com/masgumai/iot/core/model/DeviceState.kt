package com.masgumai.iot.core.model

import kotlinx.serialization.Serializable

@Serializable
data class DeviceState(
    val isOn: Boolean? = null,
    val brightness: Int? = null,
    val colorTempKelvin: Int? = null,
    val colorHex: String? = null,
    val targetTemp: Int? = null,
    val currentTemp: Float? = null,
    val mode: String? = null,
    val fanSpeed: String? = null,
    val volume: Int? = null,
    val isMuted: Boolean? = null,
    val inputSource: String? = null,
    val isLocked: Boolean? = null,
    val isOpen: Boolean? = null,
    val positionPercent: Int? = null,
    val vacuumStatus: String? = null,
    val sensorValue: String? = null,
    val sensorUnit: String? = null,
    val isStreaming: Boolean? = null,
    val isOnline: Boolean = true,
    val lastUpdatedMillis: Long = 0L,
    val extra: Map<String, String> = emptyMap()
) {
    fun applyOptimistic(command: Command, timestamp: Long = System.currentTimeMillis()): DeviceState {
        return when (command) {
            is Command.SetPower -> copy(isOn = command.on, lastUpdatedMillis = timestamp)
            is Command.SetBrightness -> copy(brightness = command.level, isOn = command.level > 0, lastUpdatedMillis = timestamp)
            is Command.SetColorTemp -> copy(colorTempKelvin = command.kelvin, lastUpdatedMillis = timestamp)
            is Command.SetColor -> copy(colorHex = command.rgbHex, lastUpdatedMillis = timestamp)
            is Command.SetTemperature -> copy(targetTemp = command.celsius, lastUpdatedMillis = timestamp)
            is Command.SetMode -> copy(mode = command.mode, lastUpdatedMillis = timestamp)
            is Command.SetFanSpeed -> copy(fanSpeed = command.speed, lastUpdatedMillis = timestamp)
            Command.VolumeUp -> copy(volume = ((volume ?: 10) + 2).coerceAtMost(100), isMuted = false, lastUpdatedMillis = timestamp)
            Command.VolumeDown -> copy(volume = ((volume ?: 10) - 2).coerceAtLeast(0), lastUpdatedMillis = timestamp)
            is Command.SetVolume -> copy(volume = command.level.coerceIn(0, 100), isMuted = command.level == 0, lastUpdatedMillis = timestamp)
            is Command.SetMute -> copy(isMuted = command.muted, lastUpdatedMillis = timestamp)
            is Command.SetInputSource -> copy(inputSource = command.source, lastUpdatedMillis = timestamp)
            is Command.SetLock -> copy(isLocked = command.locked, lastUpdatedMillis = timestamp)
            is Command.SetOpenClose -> copy(isOpen = command.open, positionPercent = if (command.open) 100 else 0, lastUpdatedMillis = timestamp)
            is Command.SetPositionPercent -> copy(positionPercent = command.percent.coerceIn(0, 100), isOpen = command.percent > 0, lastUpdatedMillis = timestamp)
            Command.StartStream -> copy(isStreaming = true, lastUpdatedMillis = timestamp)
            Command.StopStream -> copy(isStreaming = false, lastUpdatedMillis = timestamp)
            Command.VacuumStart -> copy(vacuumStatus = "Membersihkan", isOn = true, lastUpdatedMillis = timestamp)
            Command.VacuumPause -> copy(vacuumStatus = "Dijeda", lastUpdatedMillis = timestamp)
            Command.VacuumDock -> copy(vacuumStatus = "Kembali ke Dock", isOn = false, lastUpdatedMillis = timestamp)
            Command.RefreshState -> copy(lastUpdatedMillis = timestamp)
        }
    }
}
