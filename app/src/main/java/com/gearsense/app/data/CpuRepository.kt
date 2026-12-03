package com.gearsense.app.data

import android.os.Build
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive

data class CpuCoreSnapshot(
  val index: Int,
  val isOnline: Boolean,
  val currentFreqKHz: Long?,
  val minFreqKHz: Long?,
  val maxFreqKHz: Long?,
  val currentFreqFormatted: String?,
  val minFreqFormatted: String?,
  val maxFreqFormatted: String?,
  val relativeLoad: Float?,
)

data class CpuInfo(
  val architectureLabel: String,
  val supportedAbis: List<String>,
  val has64BitSupport: Boolean,
  val has32BitSupport: Boolean,
  val physicalCoreCount: Int,
  val coreTopologyLabel: String,
  val socName: String,
  val implementerName: String?,
  val highlightedFeatures: String?,
  val isProcCpuInfoReadable: Boolean,
  val isSysfsFreqReadable: Boolean,
  val cores: List<CpuCoreSnapshot>,
)

class CpuRepository {
  private val polishLocale: Locale = Locale.forLanguageTag("pl-PL")

  private data class StaticCoreBounds(
    val minFreqKHz: Long?,
    val maxFreqKHz: Long?,
  )

  private data class ParsedProcCpuInfo(
    val readable: Boolean,
    val hardware: String?,
    val implementer: String?,
    val features: String?,
  )

  fun readSnapshot(): CpuInfo {
    val coreCount = detectPhysicalCoreCount()
    val staticBounds = (0 until coreCount).map { readStaticCoreBounds(it) }
    val procInfo = readProcCpuInfoSafely()
    return buildCpuInfo(
      coreCount = coreCount,
      staticBounds = staticBounds,
      procInfo = procInfo,
    )
  }

  fun observeCpuInfo(intervalMs: Long = 1_500L): Flow<CpuInfo> = flow {
    val coreCount = detectPhysicalCoreCount()
    val staticBounds = (0 until coreCount).map { readStaticCoreBounds(it) }
    val procInfo = readProcCpuInfoSafely()

    while (currentCoroutineContext().isActive) {
      emit(
        buildCpuInfo(
          coreCount = coreCount,
          staticBounds = staticBounds,
          procInfo = procInfo,
        )
      )
      delay(intervalMs)
    }
  }.flowOn(Dispatchers.IO)

  private fun buildCpuInfo(
    coreCount: Int,
    staticBounds: List<StaticCoreBounds>,
    procInfo: ParsedProcCpuInfo,
  ): CpuInfo {
    val supportedAbis = Build.SUPPORTED_ABIS.orEmpty().toList()
    val primaryAbi = supportedAbis.firstOrNull().orEmpty()
    val has64Bit = Build.SUPPORTED_64_BIT_ABIS.orEmpty().isNotEmpty()
    val has32Bit = Build.SUPPORTED_32_BIT_ABIS.orEmpty().isNotEmpty()

    val cores = (0 until coreCount).map { index ->
      val bounds = staticBounds.getOrNull(index) ?: StaticCoreBounds(null, null)
      val onlineFlag = readLongSafely("/sys/devices/system/cpu/cpu$index/online")
      val isOnline = onlineFlag == null || onlineFlag == 1L

      val curFreqKHz = if (isOnline) {
        readLongSafely("/sys/devices/system/cpu/cpu$index/cpufreq/scaling_cur_freq")
          ?: readLongSafely("/sys/devices/system/cpu/cpu$index/cpufreq/cpuinfo_cur_freq")
      } else {
        null
      }

      val effectiveMaxKHz = bounds.maxFreqKHz
        ?: readLongSafely("/sys/devices/system/cpu/cpu$index/cpufreq/scaling_max_freq")
      val effectiveMinKHz = bounds.minFreqKHz
        ?: readLongSafely("/sys/devices/system/cpu/cpu$index/cpufreq/scaling_min_freq")

      val relativeLoad = if (curFreqKHz != null && effectiveMaxKHz != null && effectiveMaxKHz > 0L) {
        (curFreqKHz.toFloat() / effectiveMaxKHz.toFloat()).coerceIn(0f, 1f)
      } else {
        null
      }

      CpuCoreSnapshot(
        index = index,
        isOnline = isOnline,
        currentFreqKHz = curFreqKHz,
        minFreqKHz = effectiveMinKHz,
        maxFreqKHz = effectiveMaxKHz,
        currentFreqFormatted = curFreqKHz?.let(::formatFrequencyKHz),
        minFreqFormatted = effectiveMinKHz?.let(::formatFrequencyKHz),
        maxFreqFormatted = effectiveMaxKHz?.let(::formatFrequencyKHz),
        relativeLoad = relativeLoad,
      )
    }

    val isSysfsFreqReadable = cores.any { it.currentFreqKHz != null }
    val topologyLabel = buildCoreTopologyLabel(coreCount, cores)

    return CpuInfo(
      architectureLabel = mapAbiToHumanArchitecture(primaryAbi),
      supportedAbis = supportedAbis,
      has64BitSupport = has64Bit,
      has32BitSupport = has32Bit,
      physicalCoreCount = coreCount,
      coreTopologyLabel = topologyLabel,
      socName = resolveSocName(procInfo.hardware),
      implementerName = procInfo.implementer,
      highlightedFeatures = procInfo.features,
      isProcCpuInfoReadable = procInfo.readable,
      isSysfsFreqReadable = isSysfsFreqReadable,
      cores = cores,
    )
  }

  private fun readStaticCoreBounds(coreIndex: Int): StaticCoreBounds {
    val minFreq = readLongSafely("/sys/devices/system/cpu/cpu$coreIndex/cpufreq/cpuinfo_min_freq")
      ?: readLongSafely("/sys/devices/system/cpu/cpu$coreIndex/cpufreq/scaling_min_freq")
    val maxFreq = readLongSafely("/sys/devices/system/cpu/cpu$coreIndex/cpufreq/cpuinfo_max_freq")
      ?: readLongSafely("/sys/devices/system/cpu/cpu$coreIndex/cpufreq/scaling_max_freq")
    return StaticCoreBounds(minFreqKHz = minFreq, maxFreqKHz = maxFreq)
  }

  private fun detectPhysicalCoreCount(): Int {
    val fromPossible = readFileTextSafely("/sys/devices/system/cpu/possible")?.let(::parseCpuRangeCount)
    if (fromPossible != null && fromPossible > 0) return fromPossible

    val fromPresent = readFileTextSafely("/sys/devices/system/cpu/present")?.let(::parseCpuRangeCount)
    if (fromPresent != null && fromPresent > 0) return fromPresent

    val fromDir = runCatching {
      File("/sys/devices/system/cpu")
        .listFiles { file -> file.isDirectory && CPU_DIR_REGEX.matches(file.name) }
        ?.size
    }.getOrNull()
    if (fromDir != null && fromDir > 0) return fromDir

    return Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
  }

  private fun parseCpuRangeCount(rangeSpec: String): Int? {
    var count = 0
    val tokens = rangeSpec.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return null

    for (token in tokens) {
      val parts = token.split('-')
      when (parts.size) {
        1 -> {
          parts[0].toIntOrNull() ?: return null
          count += 1
        }
        2 -> {
          val start = parts[0].toIntOrNull() ?: return null
          val end = parts[1].toIntOrNull() ?: return null
          if (end < start) return null
          count += (end - start + 1)
        }
        else -> return null
      }
    }
    return count.takeIf { it > 0 }
  }

  private fun readProcCpuInfoSafely(): ParsedProcCpuInfo {
    return runCatching {
      val file = File("/proc/cpuinfo")
      if (!file.exists() || !file.canRead()) {
        return ParsedProcCpuInfo(readable = false, hardware = null, implementer = null, features = null)
      }

      var hardware: String? = null
      var modelName: String? = null
      var implementerHex: String? = null
      var rawFeatures: String? = null

      file.bufferedReader().useLines { lines ->
        lines.forEach { line ->
          val separatorIndex = line.indexOf(':')
          if (separatorIndex <= 0) return@forEach
          val key = line.substring(0, separatorIndex).trim().lowercase(Locale.ROOT)
          val value = line.substring(separatorIndex + 1).trim()
          if (value.isEmpty()) return@forEach

          when (key) {
            "hardware" -> if (hardware == null) hardware = value
            "model name", "processor" -> {
              if (modelName == null && value.toIntOrNull() == null) {
                modelName = value
              }
            }
            "cpu implementer" -> if (implementerHex == null) implementerHex = value
            "features", "flags" -> if (rawFeatures == null) rawFeatures = value
          }
        }
      }

      val readable = hardware != null || modelName != null || implementerHex != null || rawFeatures != null
      ParsedProcCpuInfo(
        readable = readable,
        hardware = hardware ?: modelName,
        implementer = implementerHex?.let(::mapImplementerToHumanName),
        features = rawFeatures?.let(::summarizeCpuFeatures),
      )
    }.getOrElse {
      ParsedProcCpuInfo(readable = false, hardware = null, implementer = null, features = null)
    }
  }

  private fun resolveSocName(procHardware: String?): String {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val socModel = Build.SOC_MODEL.orEmpty().trim()
      val socManufacturer = Build.SOC_MANUFACTURER.orEmpty().trim()
      val isKnownModel = socModel.isNotEmpty() && !socModel.equals("unknown", ignoreCase = true)
      val isKnownManufacturer =
        socManufacturer.isNotEmpty() && !socManufacturer.equals("unknown", ignoreCase = true)

      if (isKnownModel) {
        return if (isKnownManufacturer && !socModel.startsWith(socManufacturer, ignoreCase = true)) {
          "$socManufacturer $socModel"
        } else {
          socModel
        }
      }
    }

    if (!procHardware.isNullOrBlank()) return procHardware
    return Build.HARDWARE.orEmpty().trim().ifBlank { "Nieznany" }
  }

  private fun mapAbiToHumanArchitecture(primaryAbi: String): String {
    return when (primaryAbi.lowercase(Locale.ROOT)) {
      "arm64-v8a" -> "ARM 64-bit (arm64-v8a)"
      "armeabi-v7a" -> "ARM 32-bit (armeabi-v7a)"
      "armeabi" -> "ARM 32-bit (armeabi)"
      "x86_64" -> "x86 64-bit (x86_64)"
      "x86" -> "x86 32-bit (x86)"
      "riscv64" -> "RISC-V 64-bit (riscv64)"
      "" -> System.getProperty("os.arch")?.ifBlank { "Nieznana" } ?: "Nieznana"
      else -> primaryAbi
    }
  }

  private fun mapImplementerToHumanName(hexValue: String): String {
    val normalized = hexValue.lowercase(Locale.ROOT)
    val vendor = when (normalized) {
      "0x41" -> "ARM"
      "0x42" -> "Broadcom"
      "0x43" -> "Cavium"
      "0x44" -> "DEC"
      "0x48" -> "HiSilicon"
      "0x4e" -> "NVIDIA"
      "0x50" -> "APM"
      "0x51" -> "Qualcomm"
      "0x53" -> "Samsung"
      "0x56" -> "Marvell"
      "0x61" -> "Apple"
      "0x69" -> "Intel"
      else -> null
    }
    return if (vendor != null) "$vendor ($hexValue)" else hexValue
  }

  private fun summarizeCpuFeatures(rawFeatures: String): String {
    val tokens = rawFeatures.split(WHITESPACE_REGEX).map { it.lowercase(Locale.ROOT) }.toSet()
    val highlights = buildList {
      if ("asimd" in tokens || "neon" in tokens) add("NEON / ASIMD")
      if ("aes" in tokens) add("AES")
      if ("sha2" in tokens || "sha256" in tokens) add("SHA-256")
      if ("crc32" in tokens) add("CRC32")
      if ("fphp" in tokens || "asimdhp" in tokens) add("FP16")
      if ("atomics" in tokens) add("LSE Atomics")
      if ("avx2" in tokens) add("AVX2")
      if ("sse4_2" in tokens) add("SSE4.2")
    }
    return if (highlights.isNotEmpty()) {
      "${highlights.joinToString(", ")} (${tokens.size} łącznie)"
    } else {
      "${tokens.size} obsługiwanych rozszerzeń"
    }
  }

  private fun buildCoreTopologyLabel(coreCount: Int, cores: List<CpuCoreSnapshot>): String {
    val base = if (coreCount == 1) "1-rdzeniowy" else "$coreCount-rdzeniowy"
    val maxFreqs = cores.mapNotNull { it.maxFreqKHz }
    if (maxFreqs.size != coreCount || maxFreqs.isEmpty()) return base

    val clusters = maxFreqs
      .groupingBy { it }
      .eachCount()
      .entries
      .sortedByDescending { it.key }
      .map { it.value }

    return if (clusters.size > 1) {
      "$base · układ ${clusters.joinToString("+")}"
    } else {
      base
    }
  }

  internal fun formatFrequencyKHz(kHz: Long): String {
    return if (kHz >= 1_000_000L) {
      String.format(polishLocale, "%.2f GHz", kHz / 1_000_000.0)
    } else {
      "${kHz / 1_000L} MHz"
    }
  }

  private fun readLongSafely(path: String): Long? {
    return readFileTextSafely(path)?.toLongOrNull()
  }

  private fun readFileTextSafely(path: String): String? {
    return runCatching {
      val file = File(path)
      if (!file.exists() || !file.canRead()) return null
      file.readText().trim().takeIf { it.isNotEmpty() }
    }.getOrNull()
  }

  private companion object {
    val CPU_DIR_REGEX = Regex("^cpu\\d+$")
    val WHITESPACE_REGEX = Regex("\\s+")
  }
}
