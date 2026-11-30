package com.masgumai.iot.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.masgumai.iot.core.model.DeviceType
import com.masgumai.iot.ui.theme.BluePrimary
import com.masgumai.iot.ui.theme.BluePrimaryDark
import com.masgumai.iot.ui.theme.BlueSkyAccent
import com.masgumai.iot.ui.theme.BulbYellow
import com.masgumai.iot.ui.theme.NavyText
import com.masgumai.iot.ui.theme.PlusJakartaFontFamily

/**
 * Logo vektor "IoT by MasGum.Ai": rumah dengan gelombang WiFi biru di dalamnya,
 * disandingkan dengan tulisan "IoT" tebal dan "by MasGum.Ai".
 */
@Composable
fun MasGumLogo(
    onDarkHeader: Boolean,
    modifier: Modifier = Modifier,
    iconSize: Dp = 42.dp,
    compact: Boolean = false
) {
    val titleColor = if (onDarkHeader) Color.White else NavyText
    val subtitleColor = if (onDarkHeader) Color.White.copy(alpha = 0.88f) else NavyText.copy(alpha = 0.78f)
    val houseStroke = if (onDarkHeader) Color.White else BluePrimary
    val wifiColor = if (onDarkHeader) Color(0xFF7DD3FC) else BlueSkyAccent

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.semantics { contentDescription = "Logo IoT by MasGum.Ai" }
    ) {
        HomeWifiVectorMark(
            houseColor = houseStroke,
            wifiColor = wifiColor,
            modifier = Modifier.size(iconSize)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(verticalArrangement = Arrangement.Center) {
            Text(
                text = "IoT",
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = if (compact) 22.sp else 26.sp,
                lineHeight = if (compact) 24.sp else 28.sp,
                color = titleColor
            )
            Text(
                text = "by MasGum.Ai",
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = if (compact) 11.sp else 12.sp,
                lineHeight = 14.sp,
                color = subtitleColor
            )
        }
    }
}

@Composable
fun HomeWifiVectorMark(
    houseColor: Color = BluePrimary,
    wifiColor: Color = BlueSkyAccent,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.11f

        // Atap & dinding rumah
        val roofPath = Path().apply {
            moveTo(w * 0.10f, h * 0.46f)
            lineTo(w * 0.50f, h * 0.12f)
            lineTo(w * 0.90f, h * 0.46f)
        }
        drawPath(
            path = roofPath,
            color = houseColor,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        val bodyPath = Path().apply {
            moveTo(w * 0.22f, h * 0.44f)
            lineTo(w * 0.22f, h * 0.86f)
            lineTo(w * 0.78f, h * 0.86f)
            lineTo(w * 0.78f, h * 0.44f)
        }
        drawPath(
            path = bodyPath,
            color = houseColor,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Gelombang WiFi di dalam rumah
        val cx = w * 0.50f
        val cy = h * 0.72f
        drawArc(
            color = wifiColor,
            startAngle = 225f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(cx - w * 0.22f, cy - w * 0.22f),
            size = Size(w * 0.44f, w * 0.44f),
            style = Stroke(width = stroke * 0.78f, cap = StrokeCap.Round)
        )
        drawArc(
            color = wifiColor,
            startAngle = 225f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(cx - w * 0.13f, cy - w * 0.13f),
            size = Size(w * 0.26f, w * 0.26f),
            style = Stroke(width = stroke * 0.78f, cap = StrokeCap.Round)
        )
        drawCircle(
            color = wifiColor,
            radius = stroke * 0.55f,
            center = Offset(cx, cy)
        )
    }
}

/**
 * Maskot robot putih-biru ramah dengan layar wajah biru tersenyum dan ikon rumah di dada.
 */
@Composable
fun MasGumMascot(
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier.semantics {
            contentDescription = "Maskot robot pintar IoT by MasGum.Ai"
        }
    ) {
        val w = size.width
        val h = size.height

        // Bayangan lembut di bawah robot
        drawOval(
            color = Color(0x260B4FC2),
            topLeft = Offset(w * 0.22f, h * 0.90f),
            size = Size(w * 0.56f, h * 0.08f)
        )

        // Antena kecil
        drawLine(
            color = BluePrimary,
            start = Offset(w * 0.50f, h * 0.09f),
            end = Offset(w * 0.50f, h * 0.02f),
            strokeWidth = w * 0.03f,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = BlueSkyAccent,
            radius = w * 0.045f,
            center = Offset(w * 0.50f, h * 0.03f)
        )

        // Telinga / pod biru kiri & kanan
        drawRoundRect(
            color = BluePrimary,
            topLeft = Offset(w * 0.12f, h * 0.23f),
            size = Size(w * 0.10f, h * 0.20f),
            cornerRadius = CornerRadius(w * 0.05f)
        )
        drawRoundRect(
            color = BluePrimary,
            topLeft = Offset(w * 0.78f, h * 0.23f),
            size = Size(w * 0.10f, h * 0.20f),
            cornerRadius = CornerRadius(w * 0.05f)
        )
        drawCircle(
            color = BlueSkyAccent,
            radius = w * 0.032f,
            center = Offset(w * 0.15f, h * 0.33f)
        )
        drawCircle(
            color = BlueSkyAccent,
            radius = w * 0.032f,
            center = Offset(w * 0.85f, h * 0.33f)
        )

        // Kepala robot putih
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color.White, Color(0xFFE5EFFD))),
            topLeft = Offset(w * 0.18f, h * 0.10f),
            size = Size(w * 0.64f, h * 0.44f),
            cornerRadius = CornerRadius(w * 0.20f)
        )
        drawRoundRect(
            color = Color(0xFFD0E1FA),
            topLeft = Offset(w * 0.18f, h * 0.10f),
            size = Size(w * 0.64f, h * 0.44f),
            cornerRadius = CornerRadius(w * 0.20f),
            style = Stroke(width = w * 0.018f)
        )

        // Layar wajah biru gelap
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFF0B2A5B), Color(0xFF0E4594))),
            topLeft = Offset(w * 0.24f, h * 0.17f),
            size = Size(w * 0.52f, h * 0.30f),
            cornerRadius = CornerRadius(w * 0.14f)
        )

        // Mata bahagia (^ ^)
        drawArc(
            color = BlueSkyAccent,
            startAngle = 195f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = Offset(w * 0.32f, h * 0.26f),
            size = Size(w * 0.11f, h * 0.08f),
            style = Stroke(width = w * 0.032f, cap = StrokeCap.Round)
        )
        drawArc(
            color = BlueSkyAccent,
            startAngle = 195f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = Offset(w * 0.57f, h * 0.26f),
            size = Size(w * 0.11f, h * 0.08f),
            style = Stroke(width = w * 0.032f, cap = StrokeCap.Round)
        )
        // Senyum
        drawArc(
            color = Color(0xFF7DD3FC),
            startAngle = 15f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = Offset(w * 0.42f, h * 0.31f),
            size = Size(w * 0.16f, h * 0.09f),
            style = Stroke(width = w * 0.028f, cap = StrokeCap.Round)
        )

        // Tangan melambai / jempol ramah
        drawRoundRect(
            color = Color(0xFFE2EDFF),
            topLeft = Offset(w * 0.14f, h * 0.60f),
            size = Size(w * 0.12f, h * 0.22f),
            cornerRadius = CornerRadius(w * 0.06f)
        )
        drawRoundRect(
            color = Color(0xFFE2EDFF),
            topLeft = Offset(w * 0.74f, h * 0.54f),
            size = Size(w * 0.12f, h * 0.22f),
            cornerRadius = CornerRadius(w * 0.06f)
        )

        // Badan robot putih
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color.White, Color(0xFFDCE9FC))),
            topLeft = Offset(w * 0.26f, h * 0.55f),
            size = Size(w * 0.48f, h * 0.35f),
            cornerRadius = CornerRadius(w * 0.16f)
        )
        drawRoundRect(
            color = Color(0xFFD0E1FA),
            topLeft = Offset(w * 0.26f, h * 0.55f),
            size = Size(w * 0.48f, h * 0.35f),
            cornerRadius = CornerRadius(w * 0.16f),
            style = Stroke(width = w * 0.018f)
        )

        // Ikon rumah di dada
        val chestRoof = Path().apply {
            moveTo(w * 0.39f, h * 0.70f)
            lineTo(w * 0.50f, h * 0.61f)
            lineTo(w * 0.61f, h * 0.70f)
        }
        drawPath(
            path = chestRoof,
            color = BluePrimary,
            style = Stroke(width = w * 0.028f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        val chestBody = Path().apply {
            moveTo(w * 0.42f, h * 0.69f)
            lineTo(w * 0.42f, h * 0.80f)
            lineTo(w * 0.58f, h * 0.80f)
            lineTo(w * 0.58f, h * 0.69f)
        }
        drawPath(
            path = chestBody,
            color = BluePrimary,
            style = Stroke(width = w * 0.028f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawCircle(
            color = BlueSkyAccent,
            radius = w * 0.024f,
            center = Offset(w * 0.50f, h * 0.75f)
        )
    }
}

/**
 * Ilustrasi vektor flat lembut per jenis perangkat sesuai gambar referensi.
 */
@Composable
fun DeviceIllustrationIcon(
    type: DeviceType,
    isOn: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier.semantics {
            contentDescription = "Ilustrasi ${type.labelId}"
        }
    ) {
        val w = size.width
        val h = size.height

        when (type) {
            DeviceType.AC -> {
                // Unit AC split putih + kisi biru + hembusan dingin
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(Color(0xFFF8FBFF), Color(0xFFDCE8F8))),
                    topLeft = Offset(w * 0.08f, h * 0.22f),
                    size = Size(w * 0.84f, h * 0.36f),
                    cornerRadius = CornerRadius(w * 0.08f)
                )
                drawRoundRect(
                    color = Color(0xFFBDD3F2),
                    topLeft = Offset(w * 0.08f, h * 0.22f),
                    size = Size(w * 0.84f, h * 0.36f),
                    cornerRadius = CornerRadius(w * 0.08f),
                    style = Stroke(width = w * 0.025f)
                )
                drawRoundRect(
                    color = Color(0xFF2563EB),
                    topLeft = Offset(w * 0.14f, h * 0.46f),
                    size = Size(w * 0.72f, h * 0.06f),
                    cornerRadius = CornerRadius(w * 0.03f)
                )
                // Lampu indikator kecil
                drawCircle(
                    color = if (isOn) Color(0xFF22C55E) else Color(0xFF94A3B8),
                    radius = w * 0.03f,
                    center = Offset(w * 0.80f, h * 0.33f)
                )
                // Gelombang angin dingin
                val waveColor = if (isOn) BlueSkyAccent else Color(0xFFCBD5E1)
                for (i in 0..2) {
                    val x = w * (0.28f + i * 0.22f)
                    val p = Path().apply {
                        moveTo(x, h * 0.64f)
                        quadraticTo(x - w * 0.04f, h * 0.72f, x, h * 0.80f)
                    }
                    drawPath(p, color = waveColor, style = Stroke(width = w * 0.035f, cap = StrokeCap.Round))
                }
            }

            DeviceType.TV -> {
                // Layar Smart TV lebar + penyangga
                drawRoundRect(
                    color = Color(0xFF1E293B),
                    topLeft = Offset(w * 0.10f, h * 0.18f),
                    size = Size(w * 0.80f, h * 0.52f),
                    cornerRadius = CornerRadius(w * 0.06f)
                )
                drawRoundRect(
                    brush = if (isOn) {
                        Brush.linearGradient(listOf(BluePrimaryDark, BlueSkyAccent))
                    } else {
                        Brush.linearGradient(listOf(Color(0xFF334155), Color(0xFF475569)))
                    },
                    topLeft = Offset(w * 0.14f, h * 0.22f),
                    size = Size(w * 0.72f, h * 0.44f),
                    cornerRadius = CornerRadius(w * 0.04f)
                )
                // Kaki penyangga
                drawLine(
                    color = Color(0xFF475569),
                    start = Offset(w * 0.50f, h * 0.70f),
                    end = Offset(w * 0.50f, h * 0.82f),
                    strokeWidth = w * 0.06f
                )
                drawRoundRect(
                    color = Color(0xFF334155),
                    topLeft = Offset(w * 0.32f, h * 0.80f),
                    size = Size(w * 0.36f, h * 0.06f),
                    cornerRadius = CornerRadius(w * 0.03f)
                )
            }

            DeviceType.LIGHT -> {
                // Bohlam kuning menyala lembut
                if (isOn) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(BulbYellow.copy(alpha = 0.45f), Color.Transparent),
                            center = Offset(w * 0.50f, h * 0.40f),
                            radius = w * 0.44f
                        ),
                        radius = w * 0.44f,
                        center = Offset(w * 0.50f, h * 0.40f)
                    )
                }
                val bulbBrush = if (isOn) {
                    Brush.radialGradient(listOf(Color(0xFFFEF08A), BulbYellow, Color(0xFFF59E0B)))
                } else {
                    Brush.radialGradient(listOf(Color(0xFFE2E8F0), Color(0xFFCBD5E1)))
                }
                drawCircle(
                    brush = bulbBrush,
                    radius = w * 0.24f,
                    center = Offset(w * 0.50f, h * 0.38f)
                )
                drawRoundRect(
                    brush = bulbBrush,
                    topLeft = Offset(w * 0.38f, h * 0.52f),
                    size = Size(w * 0.24f, h * 0.15f),
                    cornerRadius = CornerRadius(w * 0.04f)
                )
                // Ulir dasar abu-abu
                drawRoundRect(
                    color = Color(0xFF64748B),
                    topLeft = Offset(w * 0.39f, h * 0.67f),
                    size = Size(w * 0.22f, h * 0.13f),
                    cornerRadius = CornerRadius(w * 0.04f)
                )
                drawRoundRect(
                    color = Color(0xFF475569),
                    topLeft = Offset(w * 0.43f, h * 0.80f),
                    size = Size(w * 0.14f, h * 0.06f),
                    cornerRadius = CornerRadius(w * 0.03f)
                )
            }

            DeviceType.CAMERA -> {
                // Kamera CCTV dome/bullet putih-hitam
                drawCircle(
                    brush = Brush.verticalGradient(listOf(Color.White, Color(0xFFCBD5E1))),
                    radius = w * 0.30f,
                    center = Offset(w * 0.50f, h * 0.48f)
                )
                drawCircle(
                    color = Color(0xFF94A3B8),
                    radius = w * 0.30f,
                    center = Offset(w * 0.50f, h * 0.48f),
                    style = Stroke(width = w * 0.025f)
                )
                drawCircle(
                    color = Color(0xFF0F172A),
                    radius = w * 0.16f,
                    center = Offset(w * 0.50f, h * 0.48f)
                )
                drawCircle(
                    color = BlueSkyAccent,
                    radius = w * 0.06f,
                    center = Offset(w * 0.46f, h * 0.44f)
                )
                // Dudukan atas
                drawRoundRect(
                    color = Color(0xFF94A3B8),
                    topLeft = Offset(w * 0.28f, h * 0.14f),
                    size = Size(w * 0.44f, h * 0.10f),
                    cornerRadius = CornerRadius(w * 0.04f)
                )
            }

            DeviceType.FAN -> {
                // Kipas angin biru dengan 3 bilah + penyangga
                drawCircle(
                    color = Color(0xFFDBEAFE),
                    radius = w * 0.29f,
                    center = Offset(w * 0.50f, h * 0.42f)
                )
                drawCircle(
                    color = BluePrimary.copy(alpha = 0.45f),
                    radius = w * 0.29f,
                    center = Offset(w * 0.50f, h * 0.42f),
                    style = Stroke(width = w * 0.03f)
                )
                val bladeColor = if (isOn) BluePrimary else Color(0xFF94A3B8)
                drawOval(
                    color = bladeColor,
                    topLeft = Offset(w * 0.43f, h * 0.18f),
                    size = Size(w * 0.14f, h * 0.22f)
                )
                drawOval(
                    color = bladeColor,
                    topLeft = Offset(w * 0.27f, h * 0.42f),
                    size = Size(w * 0.20f, h * 0.13f)
                )
                drawOval(
                    color = bladeColor,
                    topLeft = Offset(w * 0.53f, h * 0.42f),
                    size = Size(w * 0.20f, h * 0.13f)
                )
                drawCircle(
                    color = NavyText,
                    radius = w * 0.06f,
                    center = Offset(w * 0.50f, h * 0.42f)
                )
                drawLine(
                    color = Color(0xFF64748B),
                    start = Offset(w * 0.50f, h * 0.71f),
                    end = Offset(w * 0.50f, h * 0.84f),
                    strokeWidth = w * 0.06f
                )
                drawRoundRect(
                    color = Color(0xFF475569),
                    topLeft = Offset(w * 0.34f, h * 0.82f),
                    size = Size(w * 0.32f, h * 0.07f),
                    cornerRadius = CornerRadius(w * 0.035f)
                )
            }

            DeviceType.GATE -> {
                // Gerbang besi abu-abu modern dengan jeruji vertikal
                drawRoundRect(
                    color = Color(0xFF475569),
                    topLeft = Offset(w * 0.10f, h * 0.26f),
                    size = Size(w * 0.80f, h * 0.56f),
                    cornerRadius = CornerRadius(w * 0.04f),
                    style = Stroke(width = w * 0.05f)
                )
                for (i in 1..5) {
                    val x = w * (0.10f + i * 0.133f)
                    drawLine(
                        color = Color(0xFF64748B),
                        start = Offset(x, h * 0.26f),
                        end = Offset(x, h * 0.82f),
                        strokeWidth = w * 0.045f
                    )
                }
                drawLine(
                    color = Color(0xFF334155),
                    start = Offset(w * 0.08f, h * 0.54f),
                    end = Offset(w * 0.92f, h * 0.54f),
                    strokeWidth = w * 0.045f
                )
            }

            DeviceType.DOOR_LOCK -> {
                // Pintu rumah cokelat + gagang kunci pintar
                drawRoundRect(
                    color = Color(0xFFE2E8F0),
                    topLeft = Offset(w * 0.22f, h * 0.12f),
                    size = Size(w * 0.56f, h * 0.76f),
                    cornerRadius = CornerRadius(w * 0.04f)
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(Color(0xFFB45309), Color(0xFF78350F))),
                    topLeft = Offset(w * 0.26f, h * 0.16f),
                    size = Size(w * 0.48f, h * 0.70f),
                    cornerRadius = CornerRadius(w * 0.03f)
                )
                // Panel pintu
                drawRoundRect(
                    color = Color(0xFF92400E),
                    topLeft = Offset(w * 0.33f, h * 0.24f),
                    size = Size(w * 0.34f, h * 0.22f),
                    cornerRadius = CornerRadius(w * 0.02f),
                    style = Stroke(width = w * 0.02f)
                )
                // Smart lock pad hitam + tombol aksen
                drawRoundRect(
                    color = Color(0xFF1E293B),
                    topLeft = Offset(w * 0.60f, h * 0.44f),
                    size = Size(w * 0.10f, h * 0.18f),
                    cornerRadius = CornerRadius(w * 0.03f)
                )
                drawCircle(
                    color = Color(0xFF22C55E),
                    radius = w * 0.022f,
                    center = Offset(w * 0.65f, h * 0.49f)
                )
            }

            DeviceType.VACUUM -> {
                // Robot pembersih bundar gelap dengan cincin biru
                drawOval(
                    brush = Brush.verticalGradient(listOf(Color(0xFF334155), Color(0xFF0F172A))),
                    topLeft = Offset(w * 0.12f, h * 0.26f),
                    size = Size(w * 0.76f, h * 0.54f)
                )
                drawOval(
                    color = if (isOn) BlueSkyAccent else Color(0xFF64748B),
                    topLeft = Offset(w * 0.20f, h * 0.32f),
                    size = Size(w * 0.60f, h * 0.38f),
                    style = Stroke(width = w * 0.03f)
                )
                drawCircle(
                    color = if (isOn) Color(0xFF22C55E) else Color(0xFF94A3B8),
                    radius = w * 0.055f,
                    center = Offset(w * 0.50f, h * 0.50f)
                )
            }

            DeviceType.SWITCH, DeviceType.SENSOR, DeviceType.CUSTOM -> {
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(Color(0xFFE0ECFF), Color(0xFFBFDBFE))),
                    topLeft = Offset(w * 0.20f, h * 0.20f),
                    size = Size(w * 0.60f, h * 0.60f),
                    cornerRadius = CornerRadius(w * 0.14f)
                )
                drawCircle(
                    color = if (isOn) BluePrimary else Color(0xFF94A3B8),
                    radius = w * 0.13f,
                    center = Offset(w * 0.50f, h * 0.50f)
                )
            }
        }
    }
}
