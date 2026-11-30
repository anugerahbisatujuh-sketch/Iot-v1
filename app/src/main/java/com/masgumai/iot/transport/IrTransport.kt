package com.masgumai.iot.transport

import android.content.Context
import android.hardware.ConsumerIrManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Transport inframerah opsional berbasis ConsumerIrManager bawaan Android.
 * Aman dipakai di HP tanpa pemancar IR (selalu mengecek hasIrEmitter()).
 */
@Singleton
class IrTransport @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val irManager: ConsumerIrManager?
        get() = runCatching {
            context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
        }.getOrNull()

    fun hasIrEmitter(): Boolean {
        return runCatching { irManager?.hasIrEmitter() == true }.getOrDefault(false)
    }

    suspend fun transmit(carrierFrequencyHz: Int, patternMicros: IntArray): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val manager = irManager ?: error("Layanan ConsumerIrManager tidak tersedia di perangkat ini")
                if (!manager.hasIrEmitter()) {
                    error("Perangkat ini tidak memiliki pemancar inframerah (IR Blaster)")
                }
                manager.transmit(carrierFrequencyHz, patternMicros)
            }
        }
}
