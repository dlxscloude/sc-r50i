package dlxs.cloude.r50i.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class SoundcorePalette(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val accentMuted: Color,
    val onAccent: Color,
    val statusConnected: Color,
    val statusWarning: Color,
    val statusDisconnected: Color,
    val isDark: Boolean
)

private val DarkPalette = SoundcorePalette(
    background = Color(0xFF111417),
    surface = Color(0xFF171C21),
    surfaceElevated = Color(0xFF1E252C),
    border = Color(0xFF28313A),
    textPrimary = Color(0xFFEDF2F4),
    textSecondary = Color(0xFF94A1AD),
    accent = Color(0xFFEDF2F4),
    accentMuted = Color(0xFF2B3640),
    onAccent = Color(0xFF161D23),
    statusConnected = Color(0xFF4ADE80),
    statusWarning = Color(0xFFFBBF24),
    statusDisconnected = Color(0xFF64748B),
    isDark = true
)

private val LightPalette = SoundcorePalette(
    background = Color(0xFFF8FAFC),
    surface = Color(0xFFEDF2F4),
    surfaceElevated = Color(0xFFFFFFFF),
    border = Color(0xFFD5DEE5),
    textPrimary = Color(0xFF161D23),
    textSecondary = Color(0xFF52606D),
    accent = Color(0xFF161D23),
    accentMuted = Color(0xFFDCE4E9),
    onAccent = Color(0xFFEDF2F4),
    statusConnected = Color(0xFF16A34A),
    statusWarning = Color(0xFFD97706),
    statusDisconnected = Color(0xFF94A3B8),
    isDark = false
)

val LocalSoundcorePalette = staticCompositionLocalOf { DarkPalette }

val TabularMonoStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontFeatureSettings = "tnum"
)

private val AppTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        letterSpacing = 0.2.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        fontFeatureSettings = "tnum"
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        fontFeatureSettings = "tnum"
    )
)

@Composable
fun SoundcoreTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkPalette else LightPalette
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            outline = palette.border
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            outline = palette.border
        )
    }

    CompositionLocalProvider(LocalSoundcorePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            content = content
        )
    }
}
