package com.masgumai.iot.core.system

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class HardwareVolumeDirection {
    UP,
    DOWN
}

/**
 * Jembatan aman antara tombol volume fisik HP pada MainActivity dengan RemoteScreen
 * ketika pengguna mengaktifkan pengaturan "Gunakan tombol volume fisik HP untuk TV".
 */
@Singleton
class HardwareVolumeDispatcher @Inject constructor() {
    @Volatile
    var isRemoteScreenInterceptActive: Boolean = false

    private val _events = MutableSharedFlow<HardwareVolumeDirection>(extraBufferCapacity = 16)
    val events: SharedFlow<HardwareVolumeDirection> = _events.asSharedFlow()

    fun tryDispatchVolume(direction: HardwareVolumeDirection): Boolean {
        if (!isRemoteScreenInterceptActive) return false
        return _events.tryEmit(direction)
    }
}
