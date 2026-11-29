package io.github.yashvanth1114.volumebooster.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BoostOrange = Color(0xFFFF8A3D)
val BoostPink = Color(0xFFFF4F7B)
val BoostTeal = Color(0xFF3DD6C6)

private val Colors = darkColorScheme(
    primary = BoostOrange,
    onPrimary = Color(0xFF2A1300),
    secondary = BoostTeal,
    onSecondary = Color(0xFF00201D),
    tertiary = BoostPink,
    background = Color(0xFF0D1015),
    onBackground = Color(0xFFE8EAF0),
    surface = Color(0xFF0D1015),
    onSurface = Color(0xFFE8EAF0),
    surfaceVariant = Color(0xFF1E232C),
    onSurfaceVariant = Color(0xFFA6ADBB),
    surfaceContainer = Color(0xFF161A21),
    surfaceContainerHigh = Color(0xFF1E232C),
    surfaceContainerHighest = Color(0xFF262C36),
    outline = Color(0xFF3A414D),
    error = Color(0xFFFF6B6B),
)

/** The app is dark-only: it is mostly used with media playing, often at night. */
@Composable
fun VolumeBoosterTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, content = content)
}
