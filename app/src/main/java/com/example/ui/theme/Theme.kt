package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemeMode {
  DARK,
  LIGHT,
  SYSTEM,
}

private val BlackBoxDarkScheme =
  darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = ElevatedCobalt,
    onPrimaryContainer = SoftIce,
    secondary = CobaltPrimary,
    onSecondary = Color.White,
    secondaryContainer = CobaltSurface,
    onSecondaryContainer = SoftIce,
    tertiary = StatusEmerald,
    onTertiary = ObsidianVoid,
    background = ObsidianVoid,
    onBackground = SoftIce,
    surface = DeepSlate,
    onSurface = SoftIce,
    surfaceVariant = CobaltSurface,
    onSurfaceVariant = MutedSteel,
    outline = OutlineNavy,
    error = StatusCrimson,
    onError = Color.White,
  )

private val BlackBoxLightScheme =
  lightColorScheme(
    primary = DaylightPrimary,
    onPrimary = Color.White,
    primaryContainer = DaylightSurfaceVariant,
    onPrimaryContainer = DaylightOnSurface,
    secondary = DaylightSecondary,
    onSecondary = Color.White,
    secondaryContainer = DaylightSurfaceVariant,
    onSecondaryContainer = DaylightOnSurface,
    tertiary = StatusEmerald,
    onTertiary = Color.White,
    background = DaylightCanvas,
    onBackground = DaylightOnSurface,
    surface = DaylightSurface,
    onSurface = DaylightOnSurface,
    surfaceVariant = DaylightSurfaceVariant,
    onSurfaceVariant = DaylightMuted,
    outline = DaylightOutline,
    error = StatusCrimson,
    onError = Color.White,
  )

private val BlackBoxShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Composable
fun BlackBoxNextTheme(
  themeMode: ThemeMode = ThemeMode.DARK,
  content: @Composable () -> Unit,
) {
  val useDark =
    when (themeMode) {
      ThemeMode.DARK -> true
      ThemeMode.LIGHT -> false
      ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
  val colorScheme = if (useDark) BlackBoxDarkScheme else BlackBoxLightScheme
  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window
      if (window != null) {
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !useDark
      }
    }
  }

  MaterialTheme(
    colorScheme = colorScheme,
    typography = BlackBoxTypography,
    shapes = BlackBoxShapes,
    content = content,
  )
}
