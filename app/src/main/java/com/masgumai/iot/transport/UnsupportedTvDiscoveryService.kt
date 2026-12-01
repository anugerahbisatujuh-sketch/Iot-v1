package com.masgumai.iot.transport

import com.masgumai.iot.core.driver.UnsupportedDiscoveredDevice
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Scanner paralel untuk mendeteksi TV merek lain (Samsung, Android TV / Google TV, Roku)
 * agar muncul di bagian "Ditemukan tapi belum didukung" pada layar Tambah Perangkat.
 */
@Singleton
class UnsupportedTvDiscoveryService @Inject constructor(
    private val udpTransport: UdpTransport,
    private val httpTransport: HttpTransport,
    private val mdnsDiscoveryService: MdnsDiscoveryService
) {
    fun discoverUnsupportedTvs(timeoutMs: Long = 7500L): Flow<UnsupportedDiscoveredDevice> = callbackFlow {
        val seenKeys = ConcurrentHashMap.newKeySet<String>()

        val ssdpJob = launch {
            udpTransport.broadcastAndCollect(
                targetHost = SsdpParser.SSDP_MULTICAST_HOST,
                targetPort = SsdpParser.SSDP_MULTICAST_PORT,
                payloads = listOf(
                    SsdpParser.buildMSearchPayload(SsdpParser.SAMSUNG_ST, mxSeconds = 2),
                    SsdpParser.buildMSearchPayload(SsdpParser.ROKU_ST, mxSeconds = 2),
                    SsdpParser.buildMSearchPayload("ssdp:all", mxSeconds = 2)
                ),
                timeoutMs = timeoutMs,
                repeatCount = 2
            ).collect { packet ->
                val parsed = SsdpParser.parseSsdpResponse(packet.sourceIp, packet.text) ?: return@collect
                if (parsed.vendor == SsdpTvVendor.SAMSUNG || parsed.vendor == SsdpTvVendor.ROKU) {
                    val xml = parsed.location?.let { loc ->
                        runCatching {
                            httpTransport.get(loc).getOrNull()?.body?.let { SsdpParser.parseDeviceXml(it) }
                        }.getOrNull()
                    }
                    val brand = when (parsed.vendor) {
                        SsdpTvVendor.SAMSUNG -> "Samsung TV"
                        SsdpTvVendor.ROKU -> "Roku TV"
                        else -> "Smart TV"
                    }
                    val key = "${parsed.vendor.name}_${parsed.sourceIp}"
                    if (parsed.sourceIp.isNotBlank() && seenKeys.add(key)) {
                        trySend(
                            UnsupportedDiscoveredDevice(
                                tempId = key.lowercase(),
                                name = xml?.friendlyName ?: "$brand (${parsed.sourceIp})",
                                brand = brand,
                                address = parsed.sourceIp,
                                modelInfo = xml?.modelName ?: parsed.server.takeIf { it.isNotBlank() },
                                protocolHint = if (parsed.vendor == SsdpTvVendor.SAMSUNG) {
                                    "Samsung Smart TV (SSDP) — segera hadir"
                                } else {
                                    "Roku ECP (SSDP) — segera hadir"
                                }
                            )
                        )
                    }
                }
            }
        }

        val mdnsJob = launch {
            mdnsDiscoveryService.discoverService(
                serviceType = "_androidtvremote2._tcp.",
                onUnsupportedTvFound = { device ->
                    val key = "ATV_${device.address}"
                    if (seenKeys.add(key)) {
                        trySend(device)
                    }
                }
            ).catch { /* abaikan bila NsdManager gagal */ }.collect { }
        }

        ssdpJob.join()
        mdnsJob.cancel()
        close()
        awaitClose {
            ssdpJob.cancel()
            mdnsJob.cancel()
        }
    }
}
