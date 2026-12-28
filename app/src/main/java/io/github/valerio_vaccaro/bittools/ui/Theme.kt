package io.github.valerio_vaccaro.bittools.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.valerio_vaccaro.bittools.core.Net

private val Orange = Color(0xFFF7931A)

private val Dark = darkColorScheme(
    primary = Orange, onPrimary = Color(0xFF1B1000), primaryContainer = Color(0xFF4A2C05), onPrimaryContainer = Color(0xFFFFDDB8),
    secondary = Color(0xFFFFB968), secondaryContainer = Color(0xFF3B2A14), onSecondaryContainer = Color(0xFFFFDDB8),
    background = Color(0xFF0E1016), onBackground = Color(0xFFE9EAF0), surface = Color(0xFF0E1016), onSurface = Color(0xFFE9EAF0),
    surfaceVariant = Color(0xFF232733), onSurfaceVariant = Color(0xFFA9AFC0), outline = Color(0xFF5B6172), outlineVariant = Color(0xFF2C3140),
    surfaceContainerLowest = Color(0xFF0A0C11), surfaceContainerLow = Color(0xFF151821), surfaceContainer = Color(0xFF191C26),
    surfaceContainerHigh = Color(0xFF20242F), surfaceContainerHighest = Color(0xFF292E3B),
    error = Color(0xFFFF6B6B), errorContainer = Color(0xFF4A1A1E), onErrorContainer = Color(0xFFFFD9D9),
)

private val Light = lightColorScheme(
    primary = Color(0xFF9A5600), onPrimary = Color.White, primaryContainer = Color(0xFFFFDDB8), onPrimaryContainer = Color(0xFF321A00),
    secondary = Color(0xFF7A5528), secondaryContainer = Color(0xFFFFE3C4), onSecondaryContainer = Color(0xFF2B1700),
    background = Color(0xFFF6F6FA), onBackground = Color(0xFF171920), surface = Color(0xFFF6F6FA), onSurface = Color(0xFF171920),
    surfaceVariant = Color(0xFFE6E8F0), onSurfaceVariant = Color(0xFF535969), outline = Color(0xFF7D8394), outlineVariant = Color(0xFFD5D8E3),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color(0xFFEFF0F6),
    surfaceContainerHigh = Color(0xFFE8EAF2), surfaceContainerHighest = Color(0xFFE0E3ED),
    error = Color(0xFFB3261E), errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
)

@Composable
fun BitToolsTheme(dark: Boolean, content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = if (dark) Dark else Light,
    shapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp)),
    content = content,
)

/** Every network has its own colour, so that a test wallet never looks like a real one. */
val Net.colors: Pair<Color, Color>
    get() = when (this) {
        Net.MAINNET -> Color(0xFFB45E00) to Color(0xFF7A3D00)
        Net.TESTNET3 -> Color(0xFF1E7D4F) to Color(0xFF0D4F36)
        Net.TESTNET4 -> Color(0xFF1C6E8C) to Color(0xFF0C4459)
        Net.SIGNET -> Color(0xFF7446B8) to Color(0xFF452382)
    }
