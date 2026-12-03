package com.gearsense.app.data

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class SystemThermalLevel {
  Optimal,
  Light,
  Moderate,
  Severe,
  Critical,
  Emergency,
  Shutdown,
  UnsupportedApi,
}

enum class ThermalZoneCategory(val order: Int) {
  Processor(0),
  Gpu(1),
  Battery(2),
  Chassis(3),
  Power(4),
  Memory(5),
  Modem(6),
  Display(7),
  Camera(8),
  Other(9),
}

data class ThermalZoneReading(
  val id: String,
  val displayName: String,
  val technicalName: String,
  val category: ThermalZoneCategory,
  val temperatureCelsius: Double,
  val temperatureFormatted: String,
)

data class ThermalInfo(
  val systemLevel: SystemThermalLevel,
  val zones: List<ThermalZoneReading>,
  val isSysfsAccessible: Boolean,
)

class ThermalRepository(
  private val context: Context,
) {
  private val polishLocale: Locale = Locale.forLanguageTag("pl-PL")

  fun readSnapshot(): ThermalInfo {
    val (zones, sysfsReadable) = readThermalZonesSafely()
    return ThermalInfo(
      systemLevel = readCurrentThermalLevel(),
      zones = zones,
      isSysfsAccessible = sysfsReadable,
    )
  }

  fun observeThermalInfo(pollIntervalMs: Long = 2_000L): Flow<ThermalInfo> = callbackFlow {
    val powerManager = context.getSystemService(PowerManager::class.java)
    var listener: PowerManager.OnThermalStatusChangedListener? = null

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
      val thermalListener = PowerManager.OnThermalStatusChangedListener { status ->
        val (zones, sysfsReadable) = readThermalZonesSafely()
        trySend(
          ThermalInfo(
            systemLevel = mapPowerManagerStatus(status),
            zones = zones,
            isSysfsAccessible = sysfsReadable,
          )
        )
      }
      runCatching { powerManager.addThermalStatusListener(thermalListener) }
      listener = thermalListener
    }

    trySend(readSnapshot())

    val poller = launch(Dispatchers.IO) {
      while (isActive) {
        delay(pollIntervalMs)
        trySend(readSnapshot())
      }
    }

    awaitClose {
      poller.cancel()
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null && listener != null) {
        runCatching { powerManager.removeThermalStatusListener(listener) }
      }
    }
  }.flowOn(Dispatchers.IO)

  private fun readCurrentThermalLevel(): SystemThermalLevel {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      return SystemThermalLevel.UnsupportedApi
    }
    val powerManager = context.getSystemService(PowerManager::class.java)
      ?: return SystemThermalLevel.UnsupportedApi
    return runCatching { mapPowerManagerStatus(powerManager.currentThermalStatus) }
      .getOrDefault(SystemThermalLevel.Optimal)
  }

  private fun mapPowerManagerStatus(status: Int): SystemThermalLevel {
    return when (status) {
      PowerManager.THERMAL_STATUS_NONE -> SystemThermalLevel.Optimal
      PowerManager.THERMAL_STATUS_LIGHT -> SystemThermalLevel.Light
      PowerManager.THERMAL_STATUS_MODERATE -> SystemThermalLevel.Moderate
      PowerManager.THERMAL_STATUS_SEVERE -> SystemThermalLevel.Severe
      PowerManager.THERMAL_STATUS_CRITICAL -> SystemThermalLevel.Critical
      PowerManager.THERMAL_STATUS_EMERGENCY -> SystemThermalLevel.Emergency
      PowerManager.THERMAL_STATUS_SHUTDOWN -> SystemThermalLevel.Shutdown
      else -> SystemThermalLevel.Optimal
    }
  }

  private fun readThermalZonesSafely(): Pair<List<ThermalZoneReading>, Boolean> {
    val sysfsZones = mutableListOf<ThermalZoneReading>()

    runCatching {
      val thermalRoot = File("/sys/class/thermal")
      val zoneDirs = thermalRoot
        .listFiles { file -> file.isDirectory && file.name.startsWith("thermal_zone") }
        ?.sortedBy { it.name.removePrefix("thermal_zone").toIntOrNull() ?: Int.MAX_VALUE }
        .orEmpty()

      for (dir in zoneDirs) {
        val rawType = readTextSafely(File(dir, "type")) ?: continue
        val rawTemp = readTextSafely(File(dir, "temp"))?.toDoubleOrNull() ?: continue
        val tempC = normalizeTemperatureCelsius(rawTemp) ?: continue

        val (category, friendlyLabel) = mapTechnicalZoneName(rawType)
        sysfsZones += ThermalZoneReading(
          id = dir.name,
          displayName = friendlyLabel,
          technicalName = rawType,
          category = category,
          temperatureCelsius = tempC,
          temperatureFormatted = formatTemperature(tempC),
        )
      }
    }

    val sysfsAccessible = sysfsZones.isNotEmpty()
    val merged = deduplicateZones(sysfsZones).toMutableList()

    val hasBatteryZone = merged.any { it.category == ThermalZoneCategory.Battery }
    if (!hasBatteryZone) {
      readBatteryTemperatureFallback()?.let { batteryZone ->
        merged += batteryZone
      }
    }

    val sorted = merged
      .sortedWith(compareBy<ThermalZoneReading> { it.category.order }.thenByDescending { it.temperatureCelsius })
      .take(MAX_DISPLAYED_ZONES)

    return sorted to sysfsAccessible
  }

  private fun deduplicateZones(zones: List<ThermalZoneReading>): List<ThermalZoneReading> {
    if (zones.isEmpty()) return emptyList()
    val grouped = zones.groupBy { it.displayName }
    return grouped.flatMap { (name, group) ->
      if (group.size <= 2) {
        group
      } else {
        // Keep the warmest representative sensor when a chip exposes dozens of sub-zones for the same component
        val warmest = group.maxByOrNull { it.temperatureCelsius }
        listOfNotNull(warmest?.copy(displayName = "$name (maks.)"))
      }
    }
  }

  private fun readBatteryTemperatureFallback(): ThermalZoneReading? {
    return runCatching {
      val sticky = ContextCompat.registerReceiver(
        context,
        null,
        IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        ContextCompat.RECEIVER_NOT_EXPORTED,
      ) ?: return null
      val tenths = sticky.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
      if (tenths == Int.MIN_VALUE) return null
      val tempC = tenths / 10.0
      if (tempC !in MIN_VALID_TEMP_C..MAX_VALID_TEMP_C || tempC == 0.0) return null

      ThermalZoneReading(
        id = "battery_api",
        displayName = "Bateria",
        technicalName = "BatteryManager",
        category = ThermalZoneCategory.Battery,
        temperatureCelsius = tempC,
        temperatureFormatted = formatTemperature(tempC),
      )
    }.getOrNull()
  }

  private fun normalizeTemperatureCelsius(raw: Double): Double? {
    if (!raw.isFinite() || raw == 0.0) return null
    val normalized = when {
      abs(raw) >= 1_000.0 -> raw / 1_000.0
      abs(raw) >= 150.0 -> raw / 10.0
      else -> raw
    }
    return normalized.takeIf { it in MIN_VALID_TEMP_C..MAX_VALID_TEMP_C }
  }

  private fun mapTechnicalZoneName(rawType: String): Pair<ThermalZoneCategory, String> {
    val lower = rawType.lowercase(Locale.ROOT)
    return when {
      lower.containsAny("gpu", "kgsl", "mali", "adreno", "g3d") ->
        ThermalZoneCategory.Gpu to "GPU"
      lower.containsAny("batt", "battery", "bms") ->
        ThermalZoneCategory.Battery to "Bateria"
      lower.containsAny("chg", "charger", "usb") ->
        ThermalZoneCategory.Battery to "Ładowarka / Bateria"
      lower.containsAny("skin", "quiet", "shell", "case", "surface", "xo-therm", "back", "front") ->
        ThermalZoneCategory.Chassis to "Obudowa"
      lower.containsAny("cpu", "soc", "tsens", "ap", "cluster", "big", "little", "mid", "x86_pkg", "core") ->
        ThermalZoneCategory.Processor to "Procesor"
      lower.containsAny("pmic", "pm8", "pmi", "vrm", "regulator") ->
        ThermalZoneCategory.Power to "Sekcja zasilania"
      lower.containsAny("ddr", "dram", "mem", "ufs", "emmc", "storage") ->
        ThermalZoneCategory.Memory to "Pamięć"
      lower.containsAny("modem", "mdm", "wlan", "wifi", "rf", "pa_therm", "5g") ->
        ThermalZoneCategory.Modem to "Modem / Sieć"
      lower.containsAny("disp", "display", "panel", "oled", "lcd") ->
        ThermalZoneCategory.Display to "Wyświetlacz"
      lower.containsAny("cam", "isp", "flash_led") ->
        ThermalZoneCategory.Camera to "Aparat"
      else -> {
        val cleaned = rawType
          .replace('_', ' ')
          .replace('-', ' ')
          .trim()
          .replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(polishLocale) else ch.toString() }
        ThermalZoneCategory.Other to cleaned
      }
    }
  }

  private fun String.containsAny(vararg keywords: String): Boolean {
    return keywords.any { keyword -> this.contains(keyword) }
  }

  private fun readTextSafely(file: File): String? {
    return runCatching {
      if (!file.exists() || !file.canRead()) return null
      file.readText().trim().takeIf { it.isNotEmpty() }
    }.getOrNull()
  }

  private fun formatTemperature(celsius: Double): String {
    return String.format(polishLocale, "%.1f °C", celsius)
  }

  private companion object {
    const val MIN_VALID_TEMP_C = -20.0
    const val MAX_VALID_TEMP_C = 130.0
    const val MAX_DISPLAYED_ZONES = 12
  }
}
