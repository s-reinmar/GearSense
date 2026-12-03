package com.gearsense.app.data

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive

data class DeviceIdentity(
  val model: String,
  val manufacturer: String,
  val codename: String,
  val board: String,
  val hardware: String,
)

enum class RamStatus {
  Optimal,
  High,
  LowMemory,
}

data class RamInfo(
  val totalBytes: Long,
  val availableBytes: Long,
  val usedBytes: Long,
  val usageFraction: Float,
  val usagePercent: Int,
  val totalFormatted: String,
  val usedFormatted: String,
  val availableFormatted: String,
  val status: RamStatus,
)

data class SystemInfo(
  val device: DeviceIdentity,
  val ram: RamInfo,
  val uptimeFormatted: String,
)

class SystemRepository(
  private val context: Context,
) {
  private val polishLocale: Locale = Locale.forLanguageTag("pl-PL")

  fun readSnapshot(): SystemInfo {
    return SystemInfo(
      device = readDeviceIdentity(),
      ram = readRamInfo(),
      uptimeFormatted = formatUptime(SystemClock.elapsedRealtime()),
    )
  }

  fun observeSystemInfo(intervalMs: Long = 2_000L): Flow<SystemInfo> = flow {
    while (currentCoroutineContext().isActive) {
      emit(readSnapshot())
      delay(intervalMs)
    }
  }.flowOn(Dispatchers.IO)

  private fun readDeviceIdentity(): DeviceIdentity {
    val rawManufacturer = Build.MANUFACTURER.orEmpty().trim()
    val manufacturer = rawManufacturer.replaceFirstChar { ch ->
      if (ch.isLowerCase()) ch.titlecase(polishLocale) else ch.toString()
    }.ifBlank { "Nieznany" }

    val model = Build.MODEL.orEmpty().trim().ifBlank { "Nieznany" }
    val codename = Build.DEVICE.orEmpty().trim().ifBlank { "Nieznana" }
    val board = Build.BOARD.orEmpty().trim().ifBlank { "Nieznana" }
    val hardware = Build.HARDWARE.orEmpty().trim().ifBlank { "Nieznana" }

    return DeviceIdentity(
      model = model,
      manufacturer = manufacturer,
      codename = codename,
      board = board,
      hardware = hardware,
    )
  }

  private fun readRamInfo(): RamInfo {
    val activityManager = context.getSystemService(ActivityManager::class.java)
    val memoryInfo = ActivityManager.MemoryInfo()
    activityManager?.getMemoryInfo(memoryInfo)

    val totalBytes = memoryInfo.totalMem.coerceAtLeast(0L)
    val availableBytes = memoryInfo.availMem.coerceIn(0L, totalBytes)
    val usedBytes = (totalBytes - availableBytes).coerceAtLeast(0L)
    val usageFraction =
      if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    val usagePercent = (usageFraction * 100f).toInt().coerceIn(0, 100)

    val status = when {
      memoryInfo.lowMemory || usagePercent >= 88 -> RamStatus.LowMemory
      usagePercent >= 75 -> RamStatus.High
      else -> RamStatus.Optimal
    }

    return RamInfo(
      totalBytes = totalBytes,
      availableBytes = availableBytes,
      usedBytes = usedBytes,
      usageFraction = usageFraction,
      usagePercent = usagePercent,
      totalFormatted = formatBytesToGb(totalBytes),
      usedFormatted = formatBytesToGb(usedBytes),
      availableFormatted = formatBytesToGb(availableBytes),
      status = status,
    )
  }

  private fun formatBytesToGb(bytes: Long): String {
    val gigabytes = bytes.toDouble() / BYTES_PER_GIGABYTE
    return String.format(polishLocale, "%.2f GB", gigabytes)
  }

  internal fun formatUptime(elapsedMillis: Long): String {
    val safeMillis = elapsedMillis.coerceAtLeast(0L)
    val totalSeconds = safeMillis / 1_000L
    val days = totalSeconds / 86_400L
    val hours = (totalSeconds % 86_400L) / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L

    return when {
      days > 0L -> {
        val dayLabel = if (days == 1L) "dzień" else "dni"
        "$days $dayLabel, $hours godz. $minutes min"
      }
      hours > 0L -> "$hours godz. $minutes min"
      minutes > 0L -> "$minutes min $seconds sek."
      else -> "$seconds sek."
    }
  }

  private companion object {
    const val BYTES_PER_GIGABYTE = 1024.0 * 1024.0 * 1024.0
  }
}
