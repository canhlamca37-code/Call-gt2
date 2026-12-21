package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val BeoiDarkColorScheme = darkColorScheme(
  primary = CyanPulse,
  onPrimary = Color(0xFF002320),
  primaryContainer = CyanPulseDark,
  onPrimaryContainer = CyanGlow,
  secondary = ZaloBlue,
  onSecondary = Color.White,
  secondaryContainer = ZaloBlueContainer,
  onSecondaryContainer = Color(0xFFC2DCFF),
  tertiary = StatusEmerald,
  onTertiary = Color(0xFF002819),
  tertiaryContainer = StatusEmeraldBg,
  onTertiaryContainer = Color(0xFFA7F3D0),
  background = ObsidianCanvas,
  onBackground = TextPrimary,
  surface = TitaniumSurface,
  onSurface = TextPrimary,
  surfaceVariant = TitaniumCard,
  onSurfaceVariant = TextSecondary,
  surfaceContainerLowest = Color(0xFF05080D),
  surfaceContainerLow = TitaniumSurface,
  surfaceContainer = TitaniumCard,
  surfaceContainerHigh = TitaniumElevated,
  surfaceContainerHighest = Color(0xFF233146),
  outline = TitaniumBorder,
  outlineVariant = Color(0xFF1D2839),
  error = StatusCrimson,
  onError = Color.White,
  errorContainer = StatusCrimsonBg,
  onErrorContainer = Color(0xFFFCA5A5),
)

private val BeoiLightColorScheme = lightColorScheme(
  primary = CyanLightPrimary,
  onPrimary = Color.White,
  primaryContainer = Color(0xFFC6F4EF),
  onPrimaryContainer = Color(0xFF002B27),
  secondary = ZaloBlue,
  onSecondary = Color.White,
  background = LightCanvas,
  onBackground = LightTextPrimary,
  surface = LightSurface,
  onSurface = LightTextPrimary,
  surfaceVariant = LightCard,
  onSurfaceVariant = LightTextSecondary,
  outline = LightBorder,
  error = StatusCrimson,
  onError = Color.White,
)

val BeoiShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(22.dp),
  extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun BeoiWatchConnectTheme(
  darkTheme: Boolean = true,
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) BeoiDarkColorScheme else BeoiLightColorScheme
  MaterialTheme(
    colorScheme = colorScheme,
    typography = BeoiTypography,
    shapes = BeoiShapes,
    content = content,
  )
}
