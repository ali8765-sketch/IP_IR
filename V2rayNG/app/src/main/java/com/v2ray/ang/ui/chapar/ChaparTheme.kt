package com.v2ray.ang.ui.chapar

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.v2ray.ang.ui.compose.resolveDarkTheme

// Chapar design tokens (design 1: indigo and saffron). The brand colors are those of khorasan.css in the web
// design (made before the rename, D-039); the quiet light surfaces are cooler since D-080.

private val ChaparLight = lightColorScheme(
    primary = Color(0xFF2E2A6B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE7E5F5),
    onPrimaryContainer = Color(0xFF221F55),
    secondary = Color(0xFFE8892B),
    onSecondary = Color(0xFF1E1C2E),
    secondaryContainer = Color(0xFFFFF2D9),
    onSecondaryContainer = Color(0xFF9A4A07),
    background = Color(0xFFF5F4FB),
    onBackground = Color(0xFF1E1C2E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1E1C2E),
    surfaceVariant = Color(0xFFECEAF5),
    onSurfaceVariant = Color(0xFF5A5563),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF9F8FD),
    surfaceContainer = Color(0xFFF1F0F8),
    surfaceContainerHigh = Color(0xFFF9F8FD),
    surfaceContainerHighest = Color(0xFFE8E6F2),
    outline = Color(0xFF7F7B90),
    outlineVariant = Color(0xFFDFDDEB),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFCEBE9),
    onErrorContainer = Color(0xFF8C1D17),
)

private val ChaparDark = darkColorScheme(
    primary = Color(0xFFF2A65A),
    onPrimary = Color(0xFF1E1C2E),
    primaryContainer = Color(0xFF3A2E14),
    onPrimaryContainer = Color(0xFFF8CB94),
    secondary = Color(0xFFF2A65A),
    onSecondary = Color(0xFF1E1C2E),
    secondaryContainer = Color(0xFF3A2E14),
    onSecondaryContainer = Color(0xFFF6B97A),
    background = Color(0xFF121226),
    onBackground = Color(0xFFF4EFE7),
    surface = Color(0xFF1C1C36),
    onSurface = Color(0xFFF4EFE7),
    surfaceVariant = Color(0xFF26264A),
    onSurfaceVariant = Color(0xFFBDB7CB),
    surfaceContainerLowest = Color(0xFF121226),
    surfaceContainerLow = Color(0xFF18182F),
    surfaceContainer = Color(0xFF1C1C36),
    surfaceContainerHigh = Color(0xFF26264A),
    surfaceContainerHighest = Color(0xFF30305A),
    outline = Color(0xFF8A87A6),
    outlineVariant = Color(0xFF35355A),
    error = Color(0xFFFF9A90),
    onError = Color(0xFF1E1C2E),
    errorContainer = Color(0xFF3B1E26),
    onErrorContainer = Color(0xFFFFC9C3),
)

/** Brand colors Material has no slot for. */
@Immutable
data class ChaparColors(
    val sun: Color,
    /** Soft lights behind the glass, at the top and the bottom of the screen. */
    val glow: Color,
    val glowCool: Color,
    val ok: Color,
    /** Glass (D-080): a see-through card, its lit edge, a brighter panel on it, and its soft shadow. */
    val glass: Color,
    val glassEdge: Color,
    val panel: Color,
    val shadow: Color,
    /** The dial around the power button: the empty track, and a dawn sky in steps from saffron to indigo. */
    val track: Color,
    val dawn: List<Color>,
    /** Large figures on glass; darker than the brand colors in the light theme, for contrast. */
    val download: Color,
    val upload: Color,
)

private val LightExtras = ChaparColors(
    sun = Color(0xFFE8892B),
    glow = Color(0xFFFFDDB5),
    glowCool = Color(0xFFCFCBF7),
    ok = Color(0xFF2D8A62),
    glass = Color(0x99FFFFFF),
    glassEdge = Color(0xFFFFFFFF),
    panel = Color(0xCCFFFFFF),
    shadow = Color(0xFF4A4488),
    track = Color(0xFFE9E7F3),
    dawn = listOf(
        Color(0xFFFFCB78), Color(0xFFF7AE4E), Color(0xFFE8892B), Color(0xFFDC6F4A),
        Color(0xFFBB5A78), Color(0xFF875094), Color(0xFF564899), Color(0xFF2E2A6B),
    ),
    download = Color(0xFFBF5E0B),
    upload = Color(0xFF4F4397),
)

private val DarkExtras = ChaparColors(
    sun = Color(0xFFF2A65A),
    glow = Color(0xFF5A3440),
    glowCool = Color(0xFF35327A),
    ok = Color(0xFF86D3AA),
    glass = Color(0x14FFFFFF),
    glassEdge = Color(0x4DFFFFFF),
    panel = Color(0x14FFFFFF),
    shadow = Color(0xFF000000),
    track = Color(0xFF2E2E55),
    dawn = listOf(
        Color(0xFFFFD08A), Color(0xFFF9B765), Color(0xFFF2A65A), Color(0xFFE98669),
        Color(0xFFD0759A), Color(0xFFAC74BE), Color(0xFF8F80DC), Color(0xFF8A9AF5),
    ),
    download = Color(0xFFF6B97A),
    upload = Color(0xFFB3B4FA),
)

val LocalChaparColors = staticCompositionLocalOf { LightExtras }

/**
 * Chapar's own look. Brand colors replace upstream's palette and dynamic color on purpose;
 * the light/dark choice still follows the app's theme setting.
 */
@Composable
fun ChaparTheme(
    darkTheme: Boolean = resolveDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalChaparColors provides if (darkTheme) DarkExtras else LightExtras) {
        MaterialTheme(colorScheme = if (darkTheme) ChaparDark else ChaparLight, content = content)
    }
}
