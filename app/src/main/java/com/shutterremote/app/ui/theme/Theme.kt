package com.shutterremote.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object RemoteColors {
    val Background = Color(0xFF0B0D12)
    val Surface = Color(0xFF141822)
    val SurfaceElevated = Color(0xFF1C2230)
    val Border = Color(0xFF283145)
    val TextPrimary = Color(0xFFF4F6FA)
    val TextSecondary = Color(0xFF94A0B8)
    val ShutterCrimson = Color(0xFFFF3B5C)
    val ShutterCrimsonPressed = Color(0xFFD92646)
    val ConnectedEmerald = Color(0xFF2EE59D)
    val AccentBlue = Color(0xFF4C8DFF)
    val WarningAmber = Color(0xFFFFB84D)
    val ErrorRed = Color(0xFFFF5C6C)
}

private val ShutterDarkScheme = darkColorScheme(
    primary = RemoteColors.ShutterCrimson,
    onPrimary = Color.White,
    secondary = RemoteColors.AccentBlue,
    onSecondary = Color.White,
    tertiary = RemoteColors.ConnectedEmerald,
    background = RemoteColors.Background,
    onBackground = RemoteColors.TextPrimary,
    surface = RemoteColors.Surface,
    onSurface = RemoteColors.TextPrimary,
    surfaceVariant = RemoteColors.SurfaceElevated,
    onSurfaceVariant = RemoteColors.TextSecondary,
    outline = RemoteColors.Border,
    error = RemoteColors.ErrorRed,
    onError = Color.White
)

@Composable
fun ShutterRemoteTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ShutterDarkScheme,
        content = content
    )
}
