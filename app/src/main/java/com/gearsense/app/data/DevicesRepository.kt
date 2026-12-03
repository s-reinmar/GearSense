package com.gearsense.app.data

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.Build
import java.util.Locale

data class GpuInfo(
  val renderer: String?,
  val vendor: String?,
  val openGlEsVersion: String,
  val vulkanSupported: Boolean,
  val vulkanVersionLabel: String?,
  val vulkanHardwareLevel: Int?,
)

enum class CameraFacing {
  Back,
  Front,
  External,
}

enum class Camera2LevelTier {
  High,
  Standard,
  Legacy,
}

data class CameraLensInfo(
  val cameraId: String,
  val facing: CameraFacing,
  val megapixelsFormatted: String,
  val resolutionFormatted: String?,
  val aperturesFormatted: String,
  val focalLengthsFormatted: String,
  val camera2LevelLabel: String,
  val camera2LevelTier: Camera2LevelTier,
)

data class HardwareModulesInfo(
  val hasNfc: Boolean,
  val hasNfcHce: Boolean,
  val hasBluetoothLe: Boolean,
  val hasBiometrics: Boolean,
  val biometricTypes: List<String>,
  val hasEsim: Boolean,
  val hasGps: Boolean,
  val hasUsbOtg: Boolean,
)

data class DevicesInfo(
  val gpu: GpuInfo,
  val cameras: List<CameraLensInfo>,
  val modules: HardwareModulesInfo,
)

class DevicesRepository(
  private val context: Context,
) {
  private val polishLocale: Locale = Locale.forLanguageTag("pl-PL")

  fun readDevicesInfo(): DevicesInfo {
    return DevicesInfo(
      gpu = readGpuInfo(),
      cameras = readCamerasInfo(),
      modules = readHardwareModules(),
    )
  }

  private fun readGpuInfo(): GpuInfo {
    val activityManager = context.getSystemService(ActivityManager::class.java)
    val glEsFromConfig = runCatching {
      activityManager?.deviceConfigurationInfo?.glEsVersion?.takeIf { it.isNotBlank() }
    }.getOrNull()

    val (eglRenderer, eglVendor, eglVersion) = queryOpenGlStringsSafely()

    val openGlVersion = when {
      !eglVersion.isNullOrBlank() -> eglVersion
      !glEsFromConfig.isNullOrBlank() -> "OpenGL ES $glEsFromConfig"
      else -> "OpenGL ES 2.0+"
    }

    val pm = context.packageManager
    val vulkanSupported = pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL) ||
      pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION)

    val vulkanVersion = if (vulkanSupported) {
      when {
        pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION, 0x00403000) -> "Vulkan 1.3"
        pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION, 0x00402000) -> "Vulkan 1.2"
        pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION, 0x00401000) -> "Vulkan 1.1"
        pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION, 0x00400000) -> "Vulkan 1.0"
        else -> "Vulkan"
      }
    } else {
      null
    }

    val vulkanLevel = if (vulkanSupported) {
      when {
        pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL, 1) -> 1
        pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL, 0) -> 0
        else -> 0
      }
    } else {
      null
    }

    return GpuInfo(
      renderer = eglRenderer,
      vendor = eglVendor,
      openGlEsVersion = openGlVersion,
      vulkanSupported = vulkanSupported,
      vulkanVersionLabel = vulkanVersion,
      vulkanHardwareLevel = vulkanLevel,
    )
  }

  private fun queryOpenGlStringsSafely(): Triple<String?, String?, String?> {
    return runCatching {
      val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
      if (display == EGL14.EGL_NO_DISPLAY) return Triple(null, null, null)

      val version = IntArray(2)
      if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
        return Triple(null, null, null)
      }

      var surface = EGL14.EGL_NO_SURFACE
      var eglContext = EGL14.EGL_NO_CONTEXT
      try {
        val configAttribs = intArrayOf(
          EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
          EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
          EGL14.EGL_RED_SIZE, 8,
          EGL14.EGL_GREEN_SIZE, 8,
          EGL14.EGL_BLUE_SIZE, 8,
          EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0) ||
          numConfigs[0] <= 0 ||
          configs[0] == null
        ) {
          return Triple(null, null, null)
        }
        val config = configs[0]

        val pbufferAttribs = intArrayOf(
          EGL14.EGL_WIDTH, 1,
          EGL14.EGL_HEIGHT, 1,
          EGL14.EGL_NONE,
        )
        surface = EGL14.eglCreatePbufferSurface(display, config, pbufferAttribs, 0)
        if (surface == EGL14.EGL_NO_SURFACE) return Triple(null, null, null)

        val es3Attribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
        eglContext = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, es3Attribs, 0)
        if (eglContext == EGL14.EGL_NO_CONTEXT) {
          val es2Attribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
          eglContext = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, es2Attribs, 0)
        }
        if (eglContext == EGL14.EGL_NO_CONTEXT) return Triple(null, null, null)

        if (!EGL14.eglMakeCurrent(display, surface, surface, eglContext)) {
          return Triple(null, null, null)
        }

        val renderer = GLES20.glGetString(GLES20.GL_RENDERER)?.trim()?.takeIf { it.isNotEmpty() }
        val vendor = GLES20.glGetString(GLES20.GL_VENDOR)?.trim()?.takeIf { it.isNotEmpty() }
        val glVersion = GLES20.glGetString(GLES20.GL_VERSION)?.trim()?.takeIf { it.isNotEmpty() }
        Triple(renderer, vendor, glVersion)
      } finally {
        EGL14.eglMakeCurrent(
          display,
          EGL14.EGL_NO_SURFACE,
          EGL14.EGL_NO_SURFACE,
          EGL14.EGL_NO_CONTEXT,
        )
        if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
        if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, eglContext)
        EGL14.eglTerminate(display)
      }
    }.getOrDefault(Triple(null, null, null))
  }

  private fun readCamerasInfo(): List<CameraLensInfo> {
    val cameraManager = context.getSystemService(CameraManager::class.java) ?: return emptyList()
    val ids = runCatching { cameraManager.cameraIdList.toList() }.getOrDefault(emptyList())

    return ids.mapNotNull { id ->
      runCatching {
        val characteristics = cameraManager.getCameraCharacteristics(id)
        val facingRaw = characteristics.get(CameraCharacteristics.LENS_FACING)
        val facing = when (facingRaw) {
          CameraCharacteristics.LENS_FACING_BACK -> CameraFacing.Back
          CameraCharacteristics.LENS_FACING_FRONT -> CameraFacing.Front
          else -> CameraFacing.External
        }

        val streamMap = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val maxJpegSize = streamMap?.getOutputSizes(ImageFormat.JPEG)
          ?.maxByOrNull { it.width.toLong() * it.height.toLong() }
        val pixelArraySize = characteristics.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
        val bestSize = maxJpegSize ?: pixelArraySize

        val (mpFormatted, resFormatted) = if (bestSize != null && bestSize.width > 0 && bestSize.height > 0) {
          val mp = (bestSize.width.toDouble() * bestSize.height.toDouble()) / 1_000_000.0
          String.format(polishLocale, "%.1f MP", mp) to "${bestSize.width} × ${bestSize.height} px"
        } else {
          "Nieznana" to null
        }

        val apertures = characteristics.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)
          ?.toList()
          ?.distinct()
          ?.sorted()
          .orEmpty()
        val aperturesFormatted = if (apertures.isNotEmpty()) {
          apertures.joinToString(", ") { String.format(polishLocale, "f/%.1f", it) }
        } else {
          "Brak danych"
        }

        val focals = characteristics.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
          ?.toList()
          ?.distinct()
          ?.sorted()
          .orEmpty()
        val focalLengthsFormatted = if (focals.isNotEmpty()) {
          focals.joinToString(", ") { String.format(polishLocale, "%.2f mm", it) }
        } else {
          "Brak danych"
        }

        val hwLevel = characteristics.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
        val (levelLabel, levelTier) = mapCamera2HardwareLevel(hwLevel)

        CameraLensInfo(
          cameraId = id,
          facing = facing,
          megapixelsFormatted = mpFormatted,
          resolutionFormatted = resFormatted,
          aperturesFormatted = aperturesFormatted,
          focalLengthsFormatted = focalLengthsFormatted,
          camera2LevelLabel = levelLabel,
          camera2LevelTier = levelTier,
        )
      }.getOrNull()
    }.sortedWith(
      compareBy<CameraLensInfo> { it.facing.ordinal }
        .thenBy { it.cameraId.toIntOrNull() ?: Int.MAX_VALUE }
    )
  }

  private fun mapCamera2HardwareLevel(level: Int?): Pair<String, Camera2LevelTier> {
    return when (level) {
      CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 ->
        "Level 3 (pełna kontrola + RAW/YUV)" to Camera2LevelTier.High
      CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL ->
        "Pełne (kontrola manualna)" to Camera2LevelTier.High
      CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED ->
        "Ograniczone (częściowa kontrola)" to Camera2LevelTier.Standard
      CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL ->
        "Zewnętrzne (USB / UVC)" to Camera2LevelTier.Standard
      CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY ->
        "Podstawowe (tryb zgodności)" to Camera2LevelTier.Legacy
      else -> "Nieznany" to Camera2LevelTier.Standard
    }
  }

  private fun readHardwareModules(): HardwareModulesInfo {
    val pm = context.packageManager

    val hasFingerprint = pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
    val hasFace = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
      pm.hasSystemFeature(PackageManager.FEATURE_FACE)
    val hasIris = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
      pm.hasSystemFeature(PackageManager.FEATURE_IRIS)

    val biometricTypes = buildList {
      if (hasFingerprint) add("Czytnik linii papilarnych")
      if (hasFace) add("Rozpoznawanie twarzy")
      if (hasIris) add("Skaner tęczówki")
    }

    val hasEsim = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
      pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_EUICC)

    return HardwareModulesInfo(
      hasNfc = pm.hasSystemFeature(PackageManager.FEATURE_NFC),
      hasNfcHce = pm.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION),
      hasBluetoothLe = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE),
      hasBiometrics = biometricTypes.isNotEmpty(),
      biometricTypes = biometricTypes,
      hasEsim = hasEsim,
      hasGps = pm.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS),
      hasUsbOtg = pm.hasSystemFeature(PackageManager.FEATURE_USB_HOST),
    )
  }
}
