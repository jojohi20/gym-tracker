package de.trainingslog.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import de.trainingslog.app.R

@Immutable
data class TlColors(
    val bg: Color,
    val ink: Color,
    val mute: Color,
    val line: Color,
    val panel: Color,
    val band: Color,
    val red: Color,
    val blue: Color,
    val dark: Boolean,
) {
    val soft: Color get() = red.copy(alpha = 0.13f)
}

val LightTl = TlColors(
    bg = Color(0xFFFFFFFF), ink = Color(0xFF141414), mute = Color(0xFF62625F), line = Color(0xFFE3E3DE),
    panel = Color(0xFFF4F4F1), band = Color(0xFF141414), red = Color(0xFFD4231B), blue = Color(0xFF1D4ED8), dark = false,
)
val DarkTl = TlColors(
    bg = Color(0xFF111214), ink = Color(0xFFF1F1EE), mute = Color(0xFFA3A39E), line = Color(0xFF2B2C30),
    panel = Color(0xFF1B1C20), band = Color(0xFF050506), red = Color(0xFFFF5D52), blue = Color(0xFF7AA2FF), dark = true,
)

val LocalTl = staticCompositionLocalOf { LightTl }

object Tl {
    val c: TlColors
        @Composable @ReadOnlyComposable get() = LocalTl.current
}

val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
)
val BarlowCondensed = FontFamily(
    Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_condensed_bold, FontWeight.Bold),
)

const val TNUM = "tnum"

/** Condensed bold for titles and big numbers. */
fun condensed(size: Int, weight: FontWeight = FontWeight.Bold) =
    TextStyle(fontFamily = BarlowCondensed, fontWeight = weight, fontSize = size.sp, lineHeight = (size * 1.1f).sp, fontFeatureSettings = TNUM)

private fun Typography.withBarlow(): Typography {
    fun TextStyle.b() = copy(fontFamily = Barlow, fontFeatureSettings = TNUM)
    return Typography(
        displayLarge.b(), displayMedium.b(), displaySmall.b(), headlineLarge.b(), headlineMedium.b(), headlineSmall.b(),
        titleLarge.b(), titleMedium.b(), titleSmall.b(), bodyLarge.b(), bodyMedium.b(), bodySmall.b(),
        labelLarge.b(), labelMedium.b(), labelSmall.b(),
    )
}

@Composable
fun TrainingslogTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val c = if (dark) DarkTl else LightTl
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = c.red, onPrimary = Color.White, primaryContainer = c.soft, onPrimaryContainer = c.ink,
        secondary = c.blue, onSecondary = Color.White,
        background = c.bg, onBackground = c.ink, surface = c.bg, onSurface = c.ink,
        surfaceVariant = c.panel, onSurfaceVariant = c.mute, outline = c.line, outlineVariant = c.line,
        surfaceContainer = c.panel, surfaceContainerHigh = c.panel, surfaceContainerHighest = c.panel,
        surfaceContainerLow = c.bg, surfaceContainerLowest = c.bg,
        inverseSurface = c.band, inverseOnSurface = Color.White, inversePrimary = DarkTl.red,
    )
    CompositionLocalProvider(LocalTl provides c) {
        MaterialTheme(colorScheme = scheme, typography = Typography().withBarlow(), content = content)
    }
}
