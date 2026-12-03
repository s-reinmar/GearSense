package com.gearsense.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val GearSenseDarkColorScheme = darkColorScheme(
  primary = AmberPrimaryDark,
  onPrimary = OnAmberPrimaryDark,
  primaryContainer = AmberPrimaryContainerDark,
  onPrimaryContainer = OnAmberPrimaryContainerDark,
  secondary = SlateSecondaryDark,
  onSecondary = OnSlateSecondaryDark,
  secondaryContainer = SlateSecondaryContainerDark,
  onSecondaryContainer = OnSlateSecondaryContainerDark,
  tertiary = SteelTertiaryDark,
  onTertiary = OnSteelTertiaryDark,
  tertiaryContainer = SteelTertiaryContainerDark,
  onTertiaryContainer = OnSteelTertiaryContainerDark,
  background = SurfaceDark,
  onBackground = OnSurfaceDark,
  surface = SurfaceDark,
  onSurface = OnSurfaceDark,
  surfaceVariant = SurfaceVariantDark,
  onSurfaceVariant = OnSurfaceVariantDark,
  outline = OutlineDark,
)

private val GearSenseLightColorScheme = lightColorScheme(
  primary = AmberPrimaryLight,
  onPrimary = OnAmberPrimaryLight,
  primaryContainer = AmberPrimaryContainerLight,
  onPrimaryContainer = OnAmberPrimaryContainerLight,
  secondary = SlateSecondaryLight,
  onSecondary = OnSlateSecondaryLight,
  secondaryContainer = SlateSecondaryContainerLight,
  onSecondaryContainer = OnSlateSecondaryContainerLight,
  tertiary = SteelTertiaryLight,
  onTertiary = OnSteelTertiaryLight,
  tertiaryContainer = SteelTertiaryContainerLight,
  onTertiaryContainer = OnSteelTertiaryContainerLight,
  background = SurfaceLight,
  onBackground = OnSurfaceLight,
  surface = SurfaceLight,
  onSurface = OnSurfaceLight,
  surfaceVariant = SurfaceVariantLight,
  onSurfaceVariant = OnSurfaceVariantLight,
  outline = OutlineLight,
)

@Composable
fun GearSenseTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  dynamicColor: Boolean = true,
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }
      darkTheme -> GearSenseDarkColorScheme
      else -> GearSenseLightColorScheme
    }

  MaterialTheme(
    colorScheme = colorScheme,
    typography = GearSenseTypography,
    content = content,
  )
}
