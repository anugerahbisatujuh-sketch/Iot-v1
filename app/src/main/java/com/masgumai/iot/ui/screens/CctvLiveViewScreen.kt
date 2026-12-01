package com.masgumai.iot.ui.screens

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Hd
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Sd
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.drivers.onvif.OnvifProtocol
import com.masgumai.iot.transport.RtspPlayerView
import com.masgumai.iot.ui.theme.BluePrimary
import com.masgumai.iot.ui.theme.GreenOn
import com.masgumai.iot.ui.theme.RedError
import kotlinx.coroutines.delay

/**
 * Layar Live View CCTV penuh dengan dukungan stream Sub (hemat data, default) & Utama (HD),
 * mode layar penuh, serta opsi FLAG_SECURE untuk memblokir screenshot / perekaman layar.
 */
@Composable
fun CctvLiveViewScreen(
    device: Device?,
    subStreamUrl: String?,
    mainStreamUrl: String?,
    blockScreenshots: Boolean,
    onToggleBlockScreenshots: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = context as? Activity

    // Default memakai Sub stream untuk hemat data dan latensi rendah
    var useMainStream by remember(device?.id) { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var isPlayerStreaming by remember { mutableStateOf(false) }
    var playerError by remember { mutableStateOf<String?>(null) }

    // Tekan kembali saat layar penuh -> keluar dari layar penuh terlebih dahulu
    BackHandler(enabled = isFullscreen) {
        isFullscreen = false
    }

    // Sinkronkan FLAG_SECURE pada Window Activity untuk melindungi privasi CCTV
    DisposableEffect(activity, blockScreenshots) {
        val window = activity?.window
        if (window != null && blockScreenshots) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    // Atur mode layar penuh (sembunyikan system bars saat fullscreen aktif)
    DisposableEffect(activity, view, isFullscreen) {
        val window = activity?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, view) else null
        if (controller != null) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isFullscreen) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    if (device == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xFF060B14)),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(
                    imageVector = Icons.Outlined.VideocamOff,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = "Kamera tidak ditemukan",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
            }
        }
        return
    }

    val isDemo = device.metadata["demo"] == "true"
    val activeUrl = remember(useMainStream, subStreamUrl, mainStreamUrl) {
        if (useMainStream) {
            mainStreamUrl?.takeIf { it.isNotBlank() } ?: subStreamUrl.orEmpty()
        } else {
            subStreamUrl?.takeIf { it.isNotBlank() } ?: mainStreamUrl.orEmpty()
        }
    }
    val hasDistinctStreams = !subStreamUrl.isNullOrBlank() &&
        !mainStreamUrl.isNullOrBlank() &&
        subStreamUrl != mainStreamUrl
    val sanitizedEndpoint = remember(activeUrl) {
        OnvifProtocol.stripRtspCredentials(activeUrl)
    }
    val isLiveNow = isDemo || isPlayerStreaming || device.state.isOnline

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF060B14))
    ) {
        if (!isFullscreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("live_view_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Kembali",
                        tint = Color.White
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${device.address} • RTP over TCP",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isLiveNow) GreenOn.copy(alpha = 0.22f) else RedError.copy(alpha = 0.22f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isLiveNow) GreenOn else RedError)
                        )
                        Text(
                            text = if (isLiveNow) "LIVE" else "OFFLINE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isLiveNow) GreenOn else RedError
                        )
                    }
                }
            }
        }

        // Area pemutar video utama
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.Black)
        ) {
            if (isDemo) {
                DemoCameraPreviewCanvas(
                    deviceName = device.name,
                    streamLabel = if (useMainStream) "Utama (1080p Simulasi)" else "Sub (480p Hemat Data)",
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                RtspPlayerView(
                    rtspUrl = activeUrl,
                    forceTcp = true,
                    showControls = true,
                    onStreamingChanged = { streaming ->
                        isPlayerStreaming = streaming
                        if (streaming) playerError = null
                    },
                    onError = { err ->
                        playerError = err
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("cctv_rtsp_player")
                )
            }

            // Tombol Fullscreen mengambang di pojok kanan bawah video
            Surface(
                onClick = { isFullscreen = !isFullscreen },
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.62f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(14.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("live_view_fullscreen_button")
            ) {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isFullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                        contentDescription = if (isFullscreen) "Keluar layar penuh" else "Layar penuh",
                        tint = Color.White
                    )
                }
            }

            if (isFullscreen) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isLiveNow) GreenOn else RedError)
                        )
                        Text(
                            text = "${device.name} • ${if (useMainStream) "Utama" else "Sub"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                }
            }
        }

        if (!isFullscreen) {
            Surface(
                color = Color(0xFF0E1729),
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Pemilihan Stream Sub (Default) / Utama
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Kualitas Stream",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                            Text(
                                text = sanitizedEndpoint.ifBlank { "Alamat RTSP tidak tersedia" },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.65f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !useMainStream,
                                onClick = { useMainStream = false },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Sd, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Sub") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BluePrimary,
                                    selectedLabelColor = Color.White,
                                    selectedLeadingIconColor = Color.White,
                                    labelColor = Color.White.copy(alpha = 0.85f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("stream_selector_sub")
                            )
                            FilterChip(
                                selected = useMainStream,
                                onClick = { useMainStream = true },
                                enabled = hasDistinctStreams || isDemo || !mainStreamUrl.isNullOrBlank(),
                                leadingIcon = {
                                    Icon(Icons.Outlined.Hd, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Utama") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BluePrimary,
                                    selectedLabelColor = Color.White,
                                    selectedLeadingIconColor = Color.White,
                                    labelColor = Color.White.copy(alpha = 0.85f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("stream_selector_main")
                            )
                        }
                    }

                    // Toggle FLAG_SECURE (blokir tangkapan layar)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (blockScreenshots) Icons.Outlined.Lock else Icons.Outlined.Security,
                                contentDescription = null,
                                tint = if (blockScreenshots) GreenOn else Color.White.copy(alpha = 0.7f)
                            )
                            Column {
                                Text(
                                    text = "Blokir Screenshot (FLAG_SECURE)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White
                                )
                                Text(
                                    text = "Mencegah tangkapan & rekaman layar selama memantau CCTV",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.65f)
                                )
                            }
                        }
                        Switch(
                            checked = blockScreenshots,
                            onCheckedChange = onToggleBlockScreenshots,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("live_view_flag_secure_switch")
                        )
                    }

                    playerError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = RedError
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DemoCameraPreviewCanvas(
    deviceName: String,
    streamLabel: String,
    modifier: Modifier = Modifier
) {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            tick += 1
        }
    }

    Box(
        modifier = modifier
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF0E1B2E), Color(0xFF162C4A), Color(0xFF09121F))
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 48.dp.toPx()
            var x = 0f
            while (x < size.width) {
                drawLine(
                    color = Color.White.copy(alpha = 0.06f),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1f
                )
                x += step
            }
            var y = 0f
            while (y < size.height) {
                drawLine(
                    color = Color.White.copy(alpha = 0.06f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f
                )
                y += step
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Videocam,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(56.dp)
            )
            Text(
                text = "$deviceName • Mode Demo",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = "$streamLabel • Detik ke-$tick (simulasi lokal tanpa kamera fisik)",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.78f)
            )
        }
    }
}
