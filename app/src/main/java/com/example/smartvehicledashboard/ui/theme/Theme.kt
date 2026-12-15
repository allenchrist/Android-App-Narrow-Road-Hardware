package com.example.smartvehicledashboard.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** The app's colours: a dark, high-contrast dashboard that's easy to read in a car. */
object Palette {
    val Background = Color(0xFF0A1016)
    val Surface = Color(0xFF111A23)
    val SurfaceHigh = Color(0xFF172330)
    val Outline = Color(0xFF263545)

    val Primary = Color(0xFF38D9FF)
    val OnPrimary = Color(0xFF00222C)
    val Success = Color(0xFF35D6A0)
    val Warning = Color(0xFFFFB84D)
    val Danger = Color(0xFFFF5B64)
    val Route = Color(0xFF2F8CFF)

    val Text = Color(0xFFE8EEF4)
    val TextMuted = Color(0xFF93A3B5)
}

private val Colors = darkColorScheme(
    primary = Palette.Primary,
    onPrimary = Palette.OnPrimary,
    primaryContainer = Color(0xFF0F3A47),
    onPrimaryContainer = Palette.Primary,
    secondary = Palette.Success,
    onSecondary = Color(0xFF00281B),
    tertiary = Palette.Warning,
    error = Palette.Danger,
    onError = Color(0xFF3A0006),
    background = Palette.Background,
    onBackground = Palette.Text,
    surface = Palette.Surface,
    onSurface = Palette.Text,
    surfaceVariant = Palette.SurfaceHigh,
    onSurfaceVariant = Palette.TextMuted,
    surfaceContainerLowest = Palette.Background,
    surfaceContainerLow = Palette.Surface,
    surfaceContainer = Palette.Surface,
    surfaceContainerHigh = Palette.SurfaceHigh,
    surfaceContainerHighest = Color(0xFF1D2B3A),
    outline = Palette.Outline,
    outlineVariant = Color(0xFF1C2834),
)

private val Default = Typography()

private val AppTypography = Typography(
    displaySmall = Default.displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = Default.headlineMedium.copy(fontWeight = FontWeight.Bold),
    headlineSmall = Default.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = Default.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = Default.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = Default.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = Default.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    labelMedium = Default.labelMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp),
)

/** Large numbers on the dashboard: figures of equal width so values don't jump around. */
val NumberStyle = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.Bold,
    fontFeatureSettings = "tnum",
)

@Composable
fun DrivePulseTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = AppTypography, content = content)
}
