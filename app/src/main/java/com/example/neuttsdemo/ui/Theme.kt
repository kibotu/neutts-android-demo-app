package com.example.neuttsdemo.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

/**
 * Night palette: a deep blue-black base, layered containers, moonlight-blue primary and a
 * teal reserved for "ready / success" signals. Monospace display type is the app's voice.
 */
private val nightBase = Color(0xFF0A0F1E)

/** Not an M3 role; used for the ready dot and success accents. */
val Success = Color(0xFF6FE3A8)

fun nightColorScheme(): ColorScheme = darkColorScheme(
    primary = Color(0xFF9EC6FF),
    onPrimary = Color(0xFF00315C),
    primaryContainer = Color(0xFF164A81),
    onPrimaryContainer = Color(0xFFD3E4FF),
    secondary = Color(0xFF8ADCCB),
    onSecondary = Color(0xFF00382F),
    secondaryContainer = Color(0xFF0E5147),
    onSecondaryContainer = Color(0xFFA7F0E2),
    background = nightBase,
    onBackground = Color(0xFFE9EDF6),
    surface = nightBase,
    onSurface = Color(0xFFE9EDF6),
    surfaceVariant = Color(0xFF182238),
    surfaceContainer = Color(0xFF121A2C),
    surfaceContainerHigh = Color(0xFF182238),
    surfaceContainerHighest = Color(0xFF1E2A44),
    onSurfaceVariant = Color(0xFFA8B2C7),
    outline = Color(0xFF4A5570),
    outlineVariant = Color(0xFF2A3450),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    scrim = Color(0xFF000000),
)

private val Mono = FontFamily.Monospace

fun nightTypography(): Typography = Typography().let { t ->
    t.copy(
        displaySmall = t.displaySmall.copy(fontFamily = Mono),
        headlineSmall = t.headlineSmall.copy(fontFamily = Mono),
        titleLarge = t.titleLarge.copy(fontFamily = Mono),
        titleMedium = t.titleMedium.copy(fontFamily = Mono),
    )
}

@Composable
fun NeuTtsTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = nightColorScheme(), typography = nightTypography(), content = content)
}