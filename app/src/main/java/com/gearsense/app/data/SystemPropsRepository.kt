package com.gearsense.app.data

import android.os.Build
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale

enum class SystemPropertyGroup {
  BuildAndGetProp,
  Jvm,
  Environment,
}

data class SystemPropertyEntry(
  val id: String,
  val key: String,
  val value: String,
  val group: SystemPropertyGroup,
)

data class SystemPropertiesData(
  val entries: List<SystemPropertyEntry>,
  val isGetPropRestricted: Boolean,
)

class SystemPropsRepository {
  fun loadSystemProperties(): SystemPropertiesData {
    val entries = mutableListOf<SystemPropertyEntry>()

    // 1. Safe Build constants + non-sensitive getprop values
    val buildAndPropMap = linkedMapOf<String, String>()
    collectSafeBuildProperties(buildAndPropMap)

    val (getPropMap, getPropAccessible) = readSafeGetPropSafely()
    getPropMap.forEach { (k, v) ->
      buildAndPropMap.putIfAbsent(k, v)
    }

    if (!getPropAccessible) {
      readFallbackSafeSystemProperties(buildAndPropMap)
    }

    buildAndPropMap.entries
      .sortedBy { it.key.lowercase(Locale.ROOT) }
      .forEach { (key, value) ->
        entries += SystemPropertyEntry(
          id = "build|$key",
          key = key,
          value = value,
          group = SystemPropertyGroup.BuildAndGetProp,
        )
      }

    // 2. JVM Properties
    runCatching {
      System.getProperties().stringPropertyNames()
        .sortedBy { it.lowercase(Locale.ROOT) }
        .forEach { key ->
          val value = System.getProperty(key)?.trim().orEmpty()
          if (value.isNotEmpty()) {
            entries += SystemPropertyEntry(
              id = "jvm|$key",
              key = key,
              value = value,
              group = SystemPropertyGroup.Jvm,
            )
          }
        }
    }

    // 3. Environment variables
    runCatching {
      System.getenv()
        .entries
        .sortedBy { it.key.lowercase(Locale.ROOT) }
        .forEach { (key, value) ->
          val trimmed = value.trim()
          if (key.isNotBlank() && trimmed.isNotEmpty()) {
            entries += SystemPropertyEntry(
              id = "env|$key",
              key = key,
              value = trimmed,
              group = SystemPropertyGroup.Environment,
            )
          }
        }
    }

    return SystemPropertiesData(
      entries = entries,
      isGetPropRestricted = !getPropAccessible,
    )
  }

  private fun collectSafeBuildProperties(target: MutableMap<String, String>) {
    fun putIfPresent(key: String, raw: String?) {
      val clean = raw?.trim().orEmpty()
      if (clean.isNotEmpty() && !clean.equals("unknown", ignoreCase = true)) {
        target[key] = clean
      }
    }

    putIfPresent("Build.MANUFACTURER", Build.MANUFACTURER)
    putIfPresent("Build.BRAND", Build.BRAND)
    putIfPresent("Build.MODEL", Build.MODEL)
    putIfPresent("Build.DEVICE", Build.DEVICE)
    putIfPresent("Build.PRODUCT", Build.PRODUCT)
    putIfPresent("Build.BOARD", Build.BOARD)
    putIfPresent("Build.HARDWARE", Build.HARDWARE)
    putIfPresent("Build.BOOTLOADER", Build.BOOTLOADER)
    putIfPresent("Build.DISPLAY", Build.DISPLAY)
    putIfPresent("Build.ID", Build.ID)
    putIfPresent("Build.TYPE", Build.TYPE)
    putIfPresent("Build.TAGS", Build.TAGS)
    putIfPresent("Build.FINGERPRINT", Build.FINGERPRINT)
    putIfPresent("Build.HOST", Build.HOST)
    putIfPresent("Build.USER", Build.USER)
    putIfPresent("Build.VERSION.RELEASE", Build.VERSION.RELEASE)
    putIfPresent("Build.VERSION.SDK_INT", Build.VERSION.SDK_INT.toString())
    putIfPresent("Build.VERSION.INCREMENTAL", Build.VERSION.INCREMENTAL)
    putIfPresent("Build.VERSION.SECURITY_PATCH", Build.VERSION.SECURITY_PATCH)
    putIfPresent("Build.SUPPORTED_ABIS", Build.SUPPORTED_ABIS.joinToString(", "))
    runCatching { Build.getRadioVersion() }.getOrNull()?.let { radio ->
      putIfPresent("Build.RADIO_VERSION", radio)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      putIfPresent("Build.SOC_MANUFACTURER", Build.SOC_MANUFACTURER)
      putIfPresent("Build.SOC_MODEL", Build.SOC_MODEL)
    }
  }

  private fun readSafeGetPropSafely(): Pair<Map<String, String>, Boolean> {
    return runCatching {
      val process = ProcessBuilder("getprop")
        .redirectErrorStream(false)
        .start()

      val result = linkedMapOf<String, String>()
      BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
        var linesRead = 0
        while (linesRead < MAX_GETPROP_LINES) {
          val line = reader.readLine() ?: break
          linesRead++
          val match = GETPROP_LINE_REGEX.matchEntire(line.trim()) ?: continue
          val key = match.groupValues[1].trim()
          val value = match.groupValues[2].trim()
          if (value.isNotEmpty() && isSafePublicProperty(key)) {
            result[key] = value
          }
        }
      }

      runCatching { process.destroy() }
      result to result.isNotEmpty()
    }.getOrDefault(emptyMap<String, String>() to false)
  }

  private fun readFallbackSafeSystemProperties(target: MutableMap<String, String>) {
    val safeKeys = listOf(
      "ro.treble.enabled",
      "ro.vndk.version",
      "ro.build.ab_update",
      "ro.boot.slot_suffix",
      "ro.crypto.state",
      "ro.crypto.type",
      "ro.opengles.version",
      "ro.sf.lcd_density",
      "ro.board.platform",
      "ro.hardware.chipname",
      "dalvik.vm.heapsize",
      "dalvik.vm.heapgrowthlimit",
      "persist.sys.timezone",
    )

    runCatching {
      val sysPropsClass = Class.forName("android.os.SystemProperties")
      val getMethod = sysPropsClass.getMethod("get", String::class.java, String::class.java)
      for (key in safeKeys) {
        val value = (getMethod.invoke(null, key, "") as? String)?.trim().orEmpty()
        if (value.isNotEmpty()) {
          target.putIfAbsent(key, value)
        }
      }
    }
  }

  private fun isSafePublicProperty(key: String): Boolean {
    val lower = key.lowercase(Locale.ROOT)
    val allowedPrefix = ALLOWED_GETPROP_PREFIXES.any { lower.startsWith(it) }
    if (!allowedPrefix) return false

    val blockedKeyword = SENSITIVE_KEYWORDS.any { lower.contains(it) }
    return !blockedKeyword
  }

  private companion object {
    const val MAX_GETPROP_LINES = 400
    val GETPROP_LINE_REGEX = Regex("^\\[([^\\]]+)]:\\s*\\[(.*)]$")
    val ALLOWED_GETPROP_PREFIXES = listOf(
      "ro.build.",
      "ro.product.",
      "ro.board.",
      "ro.hardware",
      "ro.treble.",
      "ro.vndk.",
      "ro.crypto.",
      "ro.opengles.",
      "ro.sf.",
      "ro.soc.",
      "ro.dalvik.",
      "dalvik.vm.",
      "persist.sys.timezone",
      "persist.sys.locale",
    )
    val SENSITIVE_KEYWORDS = listOf(
      "serial",
      "imei",
      "meid",
      "mac",
      "btaddr",
      "wifi.addr",
      "password",
      "token",
      "secret",
      "key",
    )
  }
}
