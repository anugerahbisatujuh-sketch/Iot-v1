package com.masgumai.iot.transport

import android.annotation.SuppressLint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.InetAddress
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

class WebSocketSession internal constructor(
    private val socket: WebSocket,
    private val incomingChannel: Channel<String>,
    private val openFlag: AtomicBoolean
) {
    val incoming: Flow<String> = incomingChannel.receiveAsFlow()

    val isOpen: Boolean get() = openFlag.get()

    fun send(message: String): Boolean {
        if (!openFlag.get()) return false
        return socket.send(message)
    }

    fun close(code: Int = 1000, reason: String = "Ditutup") {
        openFlag.set(false)
        runCatching { socket.close(code, reason) }
        incomingChannel.close()
    }
}

@Singleton
class WebSocketTransport @Inject constructor(
    private val baseClient: OkHttpClient
) {
    suspend fun connect(
        url: String,
        trustSelfSignedLocalCert: Boolean = false,
        connectTimeoutMs: Long = 5000L
    ): Result<WebSocketSession> = runCatching {
        val client = if (trustSelfSignedLocalCert && url.startsWith("wss://")) {
            createLocalLanTlsClient()
        } else {
            baseClient
        }

        val openDeferred = CompletableDeferred<Unit>()
        val incomingChannel = Channel<String>(Channel.BUFFERED)
        val openFlag = AtomicBoolean(false)
        val request = Request.Builder().url(url).build()

        val socket = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    openFlag.set(true)
                    if (!openDeferred.isCompleted) {
                        openDeferred.complete(Unit)
                    }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    incomingChannel.trySend(text)
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    openFlag.set(false)
                    webSocket.close(code, reason)
                    incomingChannel.close()
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    openFlag.set(false)
                    incomingChannel.close()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    openFlag.set(false)
                    if (!openDeferred.isCompleted) {
                        openDeferred.completeExceptionally(t)
                    }
                    incomingChannel.close(t)
                }
            }
        )

        withTimeout(connectTimeoutMs) {
            openDeferred.await()
        }
        WebSocketSession(socket, incomingChannel, openFlag)
    }

    /**
     * Klien TLS khusus koneksi LAN lokal (mis. LG webOS wss://IP:3001) yang memakai sertifikat self-signed.
     * Hanya mengizinkan hostname IP privat lokal (RFC 1918 / link-local).
     */
    @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    private fun createLocalLanTlsClient(): OkHttpClient {
        val trustAllLocal = arrayOf<TrustManager>(
            object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
        )
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, trustAllLocal, SecureRandom())
        }
        return baseClient.newBuilder()
            .sslSocketFactory(sslContext.socketFactory, trustAllLocal[0] as X509TrustManager)
            .hostnameVerifier { hostname, _ ->
                runCatching {
                    val addr = InetAddress.getByName(hostname)
                    addr.isSiteLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress
                }.getOrDefault(false)
            }
            .connectTimeout(5, TimeUnit.SECONDS)
            .build()
    }
}
