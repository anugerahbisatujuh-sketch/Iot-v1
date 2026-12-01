package com.masgumai.iot.transport

import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

/**
 * Pemutar RTSP berbasis Jetpack Media3 ExoPlayer yang memaksa RTP-over-TCP,
 * memiliki indikator memuat, pesan error Bahasa Indonesia, serta reconnect otomatis.
 */
@OptIn(UnstableApi::class)
@Composable
fun RtspPlayerView(
    rtspUrl: String,
    modifier: Modifier = Modifier,
    forceTcp: Boolean = true,
    showControls: Boolean = true,
    onStreamingChanged: ((Boolean) -> Unit)? = null,
    onError: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val validUrl = remember(rtspUrl) { rtspUrl.startsWith("rtsp://", ignoreCase = true) }

    if (!validUrl) {
        Box(
            modifier = modifier
                .background(Color(0xFF0B1220))
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "URL RTSP belum dikonfigurasi",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
                textAlign = TextAlign.Center
            )
        }
        return
    }

    var retryAttempt by remember(rtspUrl) { mutableIntStateOf(0) }
    var isLoading by remember(rtspUrl) { mutableStateOf(true) }
    var errorMessage by remember(rtspUrl) { mutableStateOf<String?>(null) }
    var reconnectNonce by remember(rtspUrl) { mutableIntStateOf(0) }

    val exoPlayer = remember(rtspUrl, forceTcp, reconnectNonce) {
        val mediaSource = RtspMediaSource.Factory()
            .setForceUseRtpTcp(forceTcp)
            .setTimeoutMs(6500L)
            .createMediaSource(MediaItem.fromUri(Uri.parse(rtspUrl)))

        ExoPlayer.Builder(context).build().apply {
            setMediaSource(mediaSource)
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_BUFFERING -> {
                            isLoading = true
                        }
                        Player.STATE_READY -> {
                            isLoading = false
                            errorMessage = null
                            retryAttempt = 0
                            onStreamingChanged?.invoke(true)
                        }
                        Player.STATE_ENDED -> {
                            isLoading = true
                            onStreamingChanged?.invoke(false)
                            retryAttempt += 1
                        }
                        Player.STATE_IDLE -> {
                            onStreamingChanged?.invoke(false)
                        }
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    isLoading = false
                    onStreamingChanged?.invoke(false)
                    val friendly = translatePlaybackError(error)
                    errorMessage = friendly
                    onError?.invoke(friendly)
                    retryAttempt += 1
                }
            })
            prepare()
            playWhenReady = true
        }
    }

    // Reconnect otomatis dengan backoff bertahap saat koneksi terputus
    LaunchedEffect(retryAttempt, rtspUrl) {
        if (retryAttempt in 1..6) {
            val backoffMs = (retryAttempt * 2000L).coerceAtMost(8000L)
            delay(backoffMs)
            isLoading = true
            reconnectNonce += 1
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            onStreamingChanged?.invoke(false)
            exoPlayer.release()
        }
    }

    Box(
        modifier = modifier
            .background(Color(0xFF060B14))
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = showControls
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
                view.useController = showControls
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isLoading && errorMessage == null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.55f), MaterialTheme.shapes.medium)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(32.dp),
                    color = Color.White,
                    strokeWidth = 3.dp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Menghubungkan stream RTSP (TCP)...",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
            }
        }

        errorMessage?.let { msg ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(20.dp)
                    .background(Color(0xE6111827), MaterialTheme.shapes.large)
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (retryAttempt <= 6) {
                        "Mencoba menyambungkan ulang otomatis (percobaan $retryAttempt/6)..."
                    } else {
                        "Koneksi terputus. Tekan tombol di bawah untuk mencoba ulang."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        errorMessage = null
                        isLoading = true
                        retryAttempt = 0
                        reconnectNonce += 1
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("rtsp_retry_button")
                ) {
                    Text("Sambungkan Ulang")
                }
            }
        }
    }
}

private fun translatePlaybackError(error: PlaybackException): String {
    val raw = error.localizedMessage.orEmpty()
    return when {
        raw.contains("401") || raw.contains("Unauthorized", ignoreCase = true) ->
            "Username atau password RTSP kamera ditolak (401)."
        raw.contains("404") || raw.contains("Not Found", ignoreCase = true) ->
            "Path stream RTSP tidak ditemukan di kamera (404)."
        raw.contains("timeout", ignoreCase = true) || raw.contains("timed out", ignoreCase = true) ->
            "Waktu koneksi ke kamera RTSP habis. Pastikan HP berada di WiFi yang sama."
        else ->
            "Gagal memutar video RTSP: ${raw.ifBlank { "koneksi terputus" }}"
    }
}
