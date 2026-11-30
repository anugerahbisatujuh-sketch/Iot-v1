package com.masgumai.iot.transport

import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.ui.PlayerView

/**
 * Pemutar RTSP berbasis Jetpack Media3 ExoPlayer yang dapat dipakai ulang oleh driver kamera/CCTV.
 */
@OptIn(UnstableApi::class)
@Composable
fun RtspPlayerView(
    rtspUrl: String,
    modifier: Modifier = Modifier,
    forceTcp: Boolean = true,
    onError: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val validUrl = remember(rtspUrl) { rtspUrl.startsWith("rtsp://", ignoreCase = true) }

    if (!validUrl) {
        Box(
            modifier = modifier
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "URL RTSP belum dikonfigurasi",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val exoPlayer = remember(rtspUrl, forceTcp) {
        val mediaSource = RtspMediaSource.Factory()
            .setForceUseRtpTcp(forceTcp)
            .setTimeoutMs(6000L)
            .createMediaSource(MediaItem.fromUri(Uri.parse(rtspUrl)))

        ExoPlayer.Builder(context).build().apply {
            setMediaSource(mediaSource)
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    onError?.invoke(error.localizedMessage ?: "Gagal memutar stream RTSP")
                }
            })
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.release()
        }
    }

    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                player = exoPlayer
                useController = true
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
        },
        modifier = modifier.fillMaxSize()
    )
}
