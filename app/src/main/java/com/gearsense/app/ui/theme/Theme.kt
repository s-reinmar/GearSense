package com.gearsense.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.gearsense.app.data.ThemeMode

private val AmoledPureBlack = Color(0xFF000000)
private val AmoledSurfaceLow = Color(0xFF0A0A0A)
private val AmoledSurfaceContainer = Color(0xFF121212)
private val AmoledSurfaceHigh = Color(0xFF1A1A1A)
private val AmoledSurfaceHighest = Color(0xFF222222)
private val AmoledSurfaceVariant = Color(0xFF141414)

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

private fun ColorScheme.toAmoledBlack(): ColorScheme = copy(
  background = AmoledPureBlack,
  surface = AmoledPureBlack,
  surfaceDim = AmoledPureBlack,
  surfaceContainerLowest = AmoledPureBlack,
  surfaceContainerLow = AmoledSurfaceLow,
  surfaceContainer = AmoledSurfaceContainer,
  surfaceContainerHigh = AmoledSurfaceHigh,
  surfaceContainerHighest = AmoledSurfaceHighest,
  surfaceVariant = AmoledSurfaceVariant,
)

@Composable
fun GearSenseTheme(
  themeMode: ThemeMode = ThemeMode.System,
  darkTheme: Boolean = isSystemInDarkTheme(),
  dynamicColor: Boolean = true,
  content: @Composable () -> Unit,
) {
  val useDarkTheme = when (themeMode) {
    ThemeMode.System -> darkTheme
    ThemeMode.Light -> false
    ThemeMode.Dark, ThemeMode.Amoled -> true
  }
  val isAmoled = themeMode == ThemeMode.Amoled

  val baseColorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (useDarkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }
      useDarkTheme -> GearSenseDarkColorScheme
      else -> GearSenseLightColorScheme
    }

  val colorScheme = if (isAmoled) baseColorScheme.toAmoledBlack() else baseColorScheme

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = view.context.findThemeActivity()?.window ?: return@SideEffect
      val controller = WindowCompat.getInsetsController(window, view)
      controller.isAppearanceLightStatusBars = !useDarkTheme
      controller.isAppearanceLightNavigationBars = !useDarkTheme
    }
  }

  MaterialTheme(
    colorScheme = colorScheme,
    typography = GearSenseTypography,
    content = content,
  )
}

private tailrec fun Context.findThemeActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findThemeActivity()
  else -> null
}
