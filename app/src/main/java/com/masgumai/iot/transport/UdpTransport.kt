package com.masgumai.iot.transport

import android.content.Context
import android.net.wifi.WifiManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import javax.inject.Inject
import javax.inject.Singleton

data class UdpPacket(
    val sourceIp: String,
    val sourcePort: Int,
    val data: ByteArray
) {
    val text: String get() = String(data, Charsets.UTF_8)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is UdpPacket) return false
        return sourceIp == other.sourceIp && sourcePort == other.sourcePort && data.contentEquals(other.data)
    }

    override fun hashCode(): Int {
        var result = sourceIp.hashCode()
        result = 31 * result + sourcePort
        result = 31 * result + data.contentHashCode()
        return result
    }
}

@Singleton
class UdpTransport @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val wifiManager: WifiManager?
        get() = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    fun broadcastAndCollect(
        targetHost: String,
        targetPort: Int,
        payload: ByteArray,
        timeoutMs: Long = 3500L,
        repeatCount: Int = 2,
        bufferSize: Int = 4096
    ): Flow<UdpPacket> = flow {
        val multicastLock = wifiManager?.createMulticastLock("masgumai_iot_udp_discovery")?.apply {
            setReferenceCounted(false)
            runCatching { acquire() }
        }

        val socket = DatagramSocket().apply {
            broadcast = true
            soTimeout = 500
        }

        try {
            val address = InetAddress.getByName(targetHost)
            repeat(repeatCount) {
                val packet = DatagramPacket(payload, payload.size, address, targetPort)
                socket.send(packet)
            }

            val deadline = System.currentTimeMillis() + timeoutMs
            val receiveBuffer = ByteArray(bufferSize)

            while (currentCoroutineContext().isActive && System.currentTimeMillis() < deadline) {
                val receivePacket = DatagramPacket(receiveBuffer, receiveBuffer.size)
                try {
                    socket.receive(receivePacket)
                    val copy = receivePacket.data.copyOfRange(0, receivePacket.length)
                    emit(
                        UdpPacket(
                            sourceIp = receivePacket.address?.hostAddress.orEmpty(),
                            sourcePort = receivePacket.port,
                            data = copy
                        )
                    )
                } catch (_: SocketTimeoutException) {
                    // Lanjut menunggu sampai deadline tercapai
                }
            }
        } finally {
            runCatching { socket.close() }
            runCatching {
                if (multicastLock?.isHeld == true) {
                    multicastLock.release()
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun sendAndReceive(
        host: String,
        port: Int,
        payload: ByteArray,
        timeoutMs: Long = 3000L,
        bufferSize: Int = 4096
    ): Result<UdpPacket> = withContext(Dispatchers.IO) {
        runCatching {
            DatagramSocket().use { socket ->
                socket.soTimeout = timeoutMs.toInt()
                val address = InetAddress.getByName(host)
                val outPacket = DatagramPacket(payload, payload.size, address, port)
                socket.send(outPacket)

                val inBuffer = ByteArray(bufferSize)
                val inPacket = DatagramPacket(inBuffer, inBuffer.size)
                socket.receive(inPacket)

                UdpPacket(
                    sourceIp = inPacket.address?.hostAddress ?: host,
                    sourcePort = inPacket.port,
                    data = inPacket.data.copyOfRange(0, inPacket.length)
                )
            }
        }
    }

    suspend fun sendWakeOnLan(
        macAddress: String,
        broadcastIp: String = "255.255.255.255",
        port: Int = 9
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val macBytes = parseMacBytes(macAddress)
            val magicPacket = ByteArray(6 + 16 * macBytes.size)
            for (i in 0 until 6) {
                magicPacket[i] = 0xFF.toByte()
            }
            for (i in 6 until magicPacket.size step macBytes.size) {
                System.arraycopy(macBytes, 0, magicPacket, i, macBytes.size)
            }

            val multicastLock = wifiManager?.createMulticastLock("masgumai_wol")?.apply {
                setReferenceCounted(false)
                runCatching { acquire() }
            }

            try {
                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    val address = InetAddress.getByName(broadcastIp)
                    val packet = DatagramPacket(magicPacket, magicPacket.size, address, port)
                    // Kirim 3x untuk keandalan di WiFi lokal
                    repeat(3) {
                        socket.send(packet)
                    }
                }
            } finally {
                runCatching {
                    if (multicastLock?.isHeld == true) multicastLock.release()
                }
            }
        }
    }

    private fun parseMacBytes(macStr: String): ByteArray {
        val cleaned = macStr.trim().replace("-", ":").split(":")
        require(cleaned.size == 6) { "Format alamat MAC tidak valid: $macStr" }
        return cleaned.map { part ->
            part.toInt(16).toByte()
        }.toByteArray()
    }
}
