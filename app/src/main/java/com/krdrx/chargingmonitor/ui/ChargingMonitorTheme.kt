package com.krdrx.chargingmonitor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val HeroDarkBg = Color(0xFF0E1716)
val HeroDarkCardBg = Color(0xFF172422)
val HeroDarkCardBorder = Color(0xFF233532)
val ToscaAccent = Color(0xFF00897B)
val ToscaLightAccent = Color(0xFF4DB6AC)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF4DB6AC),
    onPrimary = Color(0xFF062522),
    primaryContainer = Color(0xFF1A3A36),
    onPrimaryContainer = Color(0xFFA7F3EB),
    secondary = Color(0xFF80CBC4),
    onSecondary = Color(0xFF0A2E2B),
    secondaryContainer = Color(0xFF1B3330),
    onSecondaryContainer = Color(0xFFB2DFDB),
    background = Color(0xFF0D1514),
    onBackground = Color(0xFFE6F1EF),
    surface = Color(0xFF131F1D),
    onSurface = Color(0xFFE6F1EF),
    surfaceVariant = Color(0xFF1B2B28),
    onSurfaceVariant = Color(0xFF9FB5B1),
    outline = Color(0xFF334B47),
    outlineVariant = Color(0xFF223532)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF00897B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB2DFDB),
    onPrimaryContainer = Color(0xFF003731),
    secondary = Color(0xFF26A69A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0F2F1),
    onSecondaryContainer = Color(0xFF004D40),
    background = Color(0xFFF3F6F6),
    onBackground = Color(0xFF111C1A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111C1A),
    surfaceVariant = Color(0xFFE8EFEF),
    onSurfaceVariant = Color(0xFF526360),
    outline = Color(0xFF829692),
    outlineVariant = Color(0xFFDCE5E4)
)

@Composable
fun ChargingMonitorTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        content = content
    )
}
