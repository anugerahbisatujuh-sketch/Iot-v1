package com.masgumai.iot.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.masgumai.iot.data.preferences.ThemeMode

private val LightColors = lightColorScheme(
    primary = BluePrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E8FF),
    onPrimaryContainer = NavyText,
    secondary = BluePrimaryDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0ECFF),
    onSecondaryContainer = NavyText,
    tertiary = GreenOn,
    onTertiary = Color.White,
    background = LightBlueBg,
    onBackground = NavyText,
    surface = CardWhite,
    onSurface = NavyText,
    surfaceVariant = LightBlueBgSoft,
    onSurfaceVariant = SlateSubtitle,
    surfaceContainerLow = Color(0xFFF7FAFF),
    surfaceContainer = CardWhite,
    surfaceContainerHigh = Color(0xFFF0F6FF),
    surfaceContainerHighest = Color(0xFFE2EDFF),
    outline = LightBorder,
    error = RedError,
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = DarkBluePrimary,
    onPrimary = Color(0xFF041C42),
    primaryContainer = Color(0xFF12366E),
    onPrimaryContainer = Color(0xFFD6E8FF),
    secondary = BlueSkyAccent,
    onSecondary = Color(0xFF04223B),
    secondaryContainer = Color(0xFF15345E),
    onSecondaryContainer = Color(0xFFCDE5FF),
    tertiary = GreenOn,
    onTertiary = Color(0xFF032C14),
    background = DarkNavyBg,
    onBackground = DarkNavyText,
    surface = DarkNavyCard,
    onSurface = DarkNavyText,
    surfaceVariant = DarkNavyElevated,
    onSurfaceVariant = DarkNavySubtitle,
    surfaceContainerLow = Color(0xFF0A1933),
    surfaceContainer = DarkNavyCard,
    surfaceContainerHigh = DarkNavyElevated,
    surfaceContainerHighest = Color(0xFF1E3764),
    outline = DarkNavyOutline,
    error = RedError,
    onError = Color.White
)

val MasGumShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun MasGumIotTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MasGumTypography,
        shapes = MasGumShapes,
        content = content
    )
}
