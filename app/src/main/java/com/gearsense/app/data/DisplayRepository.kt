package com.gearsense.app.data

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.DisplayMetrics
import android.view.Display
import android.view.WindowManager
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt

data class DisplayModeInfo(
  val modeId: Int,
  val widthPx: Int,
  val heightPx: Int,
  val refreshRateHz: Float,
  val refreshRateFormatted: String,
  val resolutionFormatted: String,
  val isActive: Boolean,
)

data class DisplayInfo(
  val widthPx: Int,
  val heightPx: Int,
  val resolutionFormatted: String,
  val aspectRatioLabel: String,
  val diagonalInchesFormatted: String,
  val densityDpi: Int,
  val densityBucket: String,
  val actualPpi: Int,
  val currentRefreshRateHz: Float,
  val currentRefreshRateFormatted: String,
  val supportedModes: List<DisplayModeInfo>,
  val supportsHdr10: Boolean,
  val supportsDolbyVision: Boolean,
  val otherHdrFormats: List<String>,
  val supportsAnyHdr: Boolean,
  val supportsWideColorGamut: Boolean,
)

class DisplayRepository(
  private val context: Context,
) {
  private val polishLocale: Locale = Locale.forLanguageTag("pl-PL")

  fun readDisplayInfo(): DisplayInfo {
    val displayManager = context.getSystemService(DisplayManager::class.java)
    val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
    val metrics = context.resources.displayMetrics
    val activeMode = display?.mode

    val (widthPx, heightPx) = resolvePhysicalResolution(display, activeMode, metrics)
    val densityDpi = metrics.densityDpi.coerceAtLeast(1)
    val densityBucket = mapDpiToBucket(densityDpi)

    val safeXdpi = sanitizeDpi(metrics.xdpi, densityDpi.toFloat())
    val safeYdpi = sanitizeDpi(metrics.ydpi, densityDpi.toFloat())
    val widthInches = widthPx.toDouble() / safeXdpi.toDouble()
    val heightInches = heightPx.toDouble() / safeYdpi.toDouble()
    val diagonalInches = hypot(widthInches, heightInches)
    val actualPpi = if (diagonalInches > 0.1) {
      (hypot(widthPx.toDouble(), heightPx.toDouble()) / diagonalInches).roundToInt()
    } else {
      densityDpi
    }

    val currentRefreshRateHz = activeMode?.refreshRate ?: display?.refreshRate ?: 60f
    val supportedModes = extractSupportedModes(display, activeMode)

    val hdrTypes = extractHdrTypes(display, activeMode)
    val supportsHdr10 = Display.HdrCapabilities.HDR_TYPE_HDR10 in hdrTypes
    val supportsDolbyVision = Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION in hdrTypes
    val otherHdrFormats = buildList {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
        Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS in hdrTypes
      ) {
        add("HDR10+")
      }
      if (Display.HdrCapabilities.HDR_TYPE_HLG in hdrTypes) {
        add("HLG")
      }
    }

    val supportsWideColorGamut = display?.isWideColorGamut
      ?: context.resources.configuration.isScreenWideColorGamut

    return DisplayInfo(
      widthPx = widthPx,
      heightPx = heightPx,
      resolutionFormatted = "$widthPx × $heightPx px",
      aspectRatioLabel = computeAspectRatioLabel(widthPx, heightPx),
      diagonalInchesFormatted = String.format(polishLocale, "%.2f″", diagonalInches),
      densityDpi = densityDpi,
      densityBucket = densityBucket,
      actualPpi = actualPpi,
      currentRefreshRateHz = currentRefreshRateHz,
      currentRefreshRateFormatted = formatRefreshRate(currentRefreshRateHz),
      supportedModes = supportedModes,
      supportsHdr10 = supportsHdr10,
      supportsDolbyVision = supportsDolbyVision,
      otherHdrFormats = otherHdrFormats,
      supportsAnyHdr = hdrTypes.isNotEmpty(),
      supportsWideColorGamut = supportsWideColorGamut,
    )
  }

  private fun resolvePhysicalResolution(
    display: Display?,
    activeMode: Display.Mode?,
    metrics: DisplayMetrics,
  ): Pair<Int, Int> {
    if (activeMode != null && activeMode.physicalWidth > 0 && activeMode.physicalHeight > 0) {
      return activeMode.physicalWidth to activeMode.physicalHeight
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val bounds = context.getSystemService(WindowManager::class.java)?.maximumWindowMetrics?.bounds
      if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
        return bounds.width() to bounds.height()
      }
    }

    if (display != null) {
      val realMetrics = DisplayMetrics()
      @Suppress("DEPRECATION")
      display.getRealMetrics(realMetrics)
      if (realMetrics.widthPixels > 0 && realMetrics.heightPixels > 0) {
        return realMetrics.widthPixels to realMetrics.heightPixels
      }
    }

    return metrics.widthPixels.coerceAtLeast(1) to metrics.heightPixels.coerceAtLeast(1)
  }

  private fun extractSupportedModes(
    display: Display?,
    activeMode: Display.Mode?,
  ): List<DisplayModeInfo> {
    val rawModes = display?.supportedModes.orEmpty()
    if (rawModes.isEmpty() && activeMode != null) {
      return listOf(activeMode.toDisplayModeInfo(isActive = true))
    }

    return rawModes
      .map { mode -> mode.toDisplayModeInfo(isActive = mode.modeId == activeMode?.modeId) }
      .sortedWith(
        compareByDescending<DisplayModeInfo> { it.isActive }
          .thenByDescending { it.widthPx * it.heightPx }
          .thenByDescending { it.refreshRateHz }
      )
  }

  private fun Display.Mode.toDisplayModeInfo(isActive: Boolean): DisplayModeInfo {
    return DisplayModeInfo(
      modeId = modeId,
      widthPx = physicalWidth,
      heightPx = physicalHeight,
      refreshRateHz = refreshRate,
      refreshRateFormatted = formatRefreshRate(refreshRate),
      resolutionFormatted = "$physicalWidth × $physicalHeight px",
      isActive = isActive,
    )
  }

  private fun extractHdrTypes(display: Display?, activeMode: Display.Mode?): Set<Int> {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && activeMode != null) {
      val modeHdr = activeMode.supportedHdrTypes.toSet()
      if (modeHdr.isNotEmpty()) return modeHdr
    }

    @Suppress("DEPRECATION")
    val legacyTypes = display?.hdrCapabilities?.supportedHdrTypes
    return legacyTypes?.toSet().orEmpty()
  }

  private fun sanitizeDpi(raw: Float, fallback: Float): Float {
    return if (raw.isFinite() && raw in 50f..1600f) raw else fallback
  }

  private fun mapDpiToBucket(dpi: Int): String = when {
    dpi <= DisplayMetrics.DENSITY_LOW -> "ldpi"
    dpi <= DisplayMetrics.DENSITY_MEDIUM -> "mdpi"
    dpi <= DisplayMetrics.DENSITY_HIGH -> "hdpi"
    dpi <= DisplayMetrics.DENSITY_XHIGH -> "xhdpi"
    dpi <= DisplayMetrics.DENSITY_XXHIGH -> "xxhdpi"
    else -> "xxxhdpi"
  }

  private fun formatRefreshRate(hz: Float): String {
    val rounded = hz.roundToInt()
    return if (kotlin.math.abs(hz - rounded) < 0.15f) {
      "$rounded Hz"
    } else {
      String.format(polishLocale, "%.1f Hz", hz)
    }
  }

  private fun computeAspectRatioLabel(width: Int, height: Int): String {
    val major = maxOf(width, height).coerceAtLeast(1)
    val minor = minOf(width, height).coerceAtLeast(1)
    val divisor = gcd(major, minor)
    val simplifiedMajor = major / divisor
    val simplifiedMinor = minor / divisor

    return if (simplifiedMajor <= 32 && simplifiedMinor <= 32) {
      "$simplifiedMajor:$simplifiedMinor"
    } else {
      val ratio = major.toDouble() / minor.toDouble()
      String.format(polishLocale, "%.2f:1", ratio)
    }
  }

  private fun gcd(a: Int, b: Int): Int {
    var x = a
    var y = b
    while (y != 0) {
      val temp = x % y
      x = y
      y = temp
    }
    return x.coerceAtLeast(1)
  }
}
