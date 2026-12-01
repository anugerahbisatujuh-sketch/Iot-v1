package com.masgumai.iot.transport

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.masgumai.iot.core.driver.UnsupportedDiscoveredDevice
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class SsdpTvVendor {
    LG_WEBOS,
    SAMSUNG,
    ROKU,
    OTHER_TV
}

data class SsdpParsedResponse(
    val sourceIp: String,
    val vendor: SsdpTvVendor,
    val st: String,
    val usn: String,
    val uuid: String?,
    val server: String,
    val location: String?,
    val friendlyLabel: String?
)

data class SsdpDeviceXmlDetails(
    val friendlyName: String?,
    val modelName: String?,
    val manufacturer: String?,
    val macAddress: String?,
    val udnUuid: String?
)

/**
 * Parser murni Kotlin untuk respons SSDP dan XML UPnP deskripsi perangkat TV agar mudah diuji unit test.
 */
object SsdpParser {

    const val SSDP_MULTICAST_HOST = "239.255.255.250"
    const val SSDP_MULTICAST_PORT = 1900
    const val LG_WEBOS_ST = "urn:lge-com:service:webos-second-screen:1"
    const val ROKU_ST = "roku:ecp"
    const val SAMSUNG_ST = "urn:samsung.com:device:RemoteControlReceiver:1"

    fun buildMSearchPayload(st: String, mxSeconds: Int = 2): ByteArray {
        return buildString {
            append("M-SEARCH * HTTP/1.1\r\n")
            append("HOST: $SSDP_MULTICAST_HOST:$SSDP_MULTICAST_PORT\r\n")
            append("MAN: \"ssdp:discover\"\r\n")
            append("MX: $mxSeconds\r\n")
            append("ST: $st\r\n")
            append("\r\n")
        }.toByteArray(Charsets.UTF_8)
    }

    fun parseHeaders(rawPacketText: String): Map<String, String> {
        val lines = rawPacketText.replace("\r\n", "\n").lines()
        if (lines.isEmpty()) return emptyMap()
        return lines.drop(1)
            .mapNotNull { line ->
                val idx = line.indexOf(':')
                if (idx <= 0) null
                else line.substring(0, idx).trim().lowercase() to line.substring(idx + 1).trim()
            }
            .toMap()
    }

    fun extractUuid(usnOrUdn: String?): String? {
        if (usnOrUdn.isNullOrBlank()) return null
        val match = Regex("""uuid:([a-zA-Z0-9\-]+)""", RegexOption.IGNORE_CASE).find(usnOrUdn)
        return match?.groupValues?.getOrNull(1)?.lowercase()
    }

    fun parseSsdpResponse(sourceIp: String, rawPacketText: String): SsdpParsedResponse? {
        val trimmed = rawPacketText.trimStart()
        if (!trimmed.startsWith("HTTP/1.", ignoreCase = true) &&
            !trimmed.startsWith("NOTIFY", ignoreCase = true)
        ) {
            return null
        }

        val headers = parseHeaders(rawPacketText)
        val st = headers["st"].orEmpty().ifBlank { headers["nt"].orEmpty() }
        val usn = headers["usn"].orEmpty()
        val server = headers["server"].orEmpty()
        val location = headers["location"]?.takeIf { it.isNotBlank() }
        val uuid = extractUuid(usn)

        val vendor = classifyVendor(st = st, usn = usn, server = server) ?: return null

        val label = when (vendor) {
            SsdpTvVendor.LG_WEBOS -> "LG webOS TV"
            SsdpTvVendor.SAMSUNG -> "Samsung Smart TV"
            SsdpTvVendor.ROKU -> "Roku TV"
            SsdpTvVendor.OTHER_TV -> "Smart TV UPnP"
        }

        return SsdpParsedResponse(
            sourceIp = sourceIp,
            vendor = vendor,
            st = st,
            usn = usn,
            uuid = uuid,
            server = server,
            location = location,
            friendlyLabel = label
        )
    }

    private fun classifyVendor(st: String, usn: String, server: String): SsdpTvVendor? {
        val combined = "$st $usn $server".lowercase()
        return when {
            st.contains("webos-second-screen", ignoreCase = true) ||
                usn.contains("lge-com", ignoreCase = true) ||
                combined.contains("webos") ||
                combined.contains("lg electronics") -> SsdpTvVendor.LG_WEBOS

            combined.contains("samsung") ||
                st.contains("samsung.com", ignoreCase = true) -> SsdpTvVendor.SAMSUNG

            st.contains("roku:ecp", ignoreCase = true) ||
                combined.contains("roku") -> SsdpTvVendor.ROKU

            else -> null
        }
    }

    fun parseDeviceXml(xmlBody: String): SsdpDeviceXmlDetails {
        val friendlyName = Regex("<friendlyName>(.*?)</friendlyName>", RegexOption.IGNORE_CASE)
            .find(xmlBody)?.groupValues?.getOrNull(1)?.trim()
        val modelName = Regex("<modelName>(.*?)</modelName>", RegexOption.IGNORE_CASE)
            .find(xmlBody)?.groupValues?.getOrNull(1)?.trim()
        val manufacturer = Regex("<manufacturer>(.*?)</manufacturer>", RegexOption.IGNORE_CASE)
            .find(xmlBody)?.groupValues?.getOrNull(1)?.trim()
        val mac = Regex("<macAddress>(.*?)</macAddress>", RegexOption.IGNORE_CASE)
            .find(xmlBody)?.groupValues?.getOrNull(1)?.trim()
        val udn = Regex("<UDN>(.*?)</UDN>", RegexOption.IGNORE_CASE)
            .find(xmlBody)?.groupValues?.getOrNull(1)?.trim()

        return SsdpDeviceXmlDetails(
            friendlyName = friendlyName,
            modelName = modelName,
            manufacturer = manufacturer,
            macAddress = mac,
            udnUuid = extractUuid(udn)
        )
    }
}

/**
 * Layanan discovery mDNS (NsdManager) untuk LG webOS (opsional) dan Android TV / Google TV (_androidtvremote2._tcp).
 */
@Singleton
class MdnsDiscoveryService @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val nsdManager: NsdManager?
        get() = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager

    fun discoverService(
        serviceType: String,
        onUnsupportedTvFound: ((UnsupportedDiscoveredDevice) -> Unit)? = null
    ): Flow<MdnsResolvedHost> = callbackFlow {
        val manager = nsdManager
        if (manager == null) {
            close()
            return@callbackFlow
        }

        val seenKeys = mutableSetOf<String>()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                val key = "${serviceInfo.serviceName}_${serviceInfo.serviceType}"
                if (!seenKeys.add(key)) return

                runCatching {
                    @Suppress("DEPRECATION")
                    manager.resolveService(
                        serviceInfo,
                        object : NsdManager.ResolveListener {
                            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit

                            override fun onServiceResolved(resolved: NsdServiceInfo) {
                                @Suppress("DEPRECATION")
                                val hostIp = resolved.host?.hostAddress
                                    ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                        resolved.hostAddresses.firstOrNull()?.hostAddress
                                    } else {
                                        null
                                    }
                                if (hostIp.isNullOrBlank()) return

                                val name = resolved.serviceName?.takeIf { it.isNotBlank() } ?: "Smart TV"
                                if (serviceType.contains("androidtvremote2", ignoreCase = true)) {
                                    onUnsupportedTvFound?.invoke(
                                        UnsupportedDiscoveredDevice(
                                            tempId = "mdns_atv_$hostIp",
                                            name = name,
                                            brand = "Android TV / Google TV",
                                            address = hostIp,
                                            modelInfo = "mDNS (_androidtvremote2._tcp)",
                                            protocolHint = "Android TV Remote v2 belum didukung"
                                        )
                                    )
                                } else {
                                    trySend(MdnsResolvedHost(name = name, ip = hostIp, serviceType = serviceType))
                                }
                            }
                        }
                    )
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                close()
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }

        val started = runCatching {
            manager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
        }.isSuccess

        if (!started) {
            close()
        }

        awaitClose {
            runCatching { manager.stopServiceDiscovery(listener) }
        }
    }
}

data class MdnsResolvedHost(
    val name: String,
    val ip: String,
    val serviceType: String
)
