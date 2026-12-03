package com.gearsense.app.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class BatteryChargeStatus {
  Charging,
  Discharging,
  Full,
  NotCharging,
  Unknown,
}

enum class BatteryPowerSource {
  Ac,
  Usb,
  Wireless,
  Dock,
  Battery,
}

enum class BatteryHealthStatus {
  Good,
  Overheat,
  Dead,
  OverVoltage,
  Cold,
  Failure,
  Unknown,
}

data class BatteryInfo(
  val levelPercent: Int,
  val chargeStatus: BatteryChargeStatus,
  val powerSource: BatteryPowerSource,
  val health: BatteryHealthStatus,
  val technology: String?,
  val temperatureCelsius: Float?,
  val temperatureFormatted: String?,
  val voltageVolts: Float?,
  val voltageFormatted: String?,
  val currentMilliAmps: Int?,
  val currentFormatted: String?,
)

class BatteryRepository(
  private val context: Context,
) {
  private val polishLocale: Locale = Locale.forLanguageTag("pl-PL")

  fun readSnapshot(): BatteryInfo {
    val stickyIntent = ContextCompat.registerReceiver(
      context,
      null,
      IntentFilter(Intent.ACTION_BATTERY_CHANGED),
      ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    return parseBatteryIntent(stickyIntent)
  }

  fun observeBatteryInfo(currentPollIntervalMs: Long = 2_000L): Flow<BatteryInfo> = callbackFlow {
    var lastIntent: Intent? = null

    val receiver = object : BroadcastReceiver() {
      override fun onReceive(ctx: Context?, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
          lastIntent = intent
          trySend(parseBatteryIntent(intent))
        }
      }
    }

    val stickyIntent = ContextCompat.registerReceiver(
      context,
      receiver,
      IntentFilter(Intent.ACTION_BATTERY_CHANGED),
      ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    lastIntent = stickyIntent
    trySend(parseBatteryIntent(stickyIntent))

    val currentPoller = launch {
      while (isActive) {
        delay(currentPollIntervalMs)
        val latest = lastIntent
        if (latest != null) {
          trySend(parseBatteryIntent(latest))
        }
      }
    }

    awaitClose {
      currentPoller.cancel()
      runCatching { context.unregisterReceiver(receiver) }
    }
  }

  private fun parseBatteryIntent(intent: Intent?): BatteryInfo {
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val levelPercent = if (level >= 0 && scale > 0) {
      ((level * 100f) / scale.toFloat()).roundToInt().coerceIn(0, 100)
    } else {
      0
    }

    val statusRaw = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
      ?: BatteryManager.BATTERY_STATUS_UNKNOWN
    val chargeStatus = when (statusRaw) {
      BatteryManager.BATTERY_STATUS_CHARGING -> BatteryChargeStatus.Charging
      BatteryManager.BATTERY_STATUS_DISCHARGING -> BatteryChargeStatus.Discharging
      BatteryManager.BATTERY_STATUS_FULL -> BatteryChargeStatus.Full
      BatteryManager.BATTERY_STATUS_NOT_CHARGING -> BatteryChargeStatus.NotCharging
      else -> BatteryChargeStatus.Unknown
    }

    val pluggedRaw = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
    val powerSource = when {
      (pluggedRaw and BatteryManager.BATTERY_PLUGGED_AC) != 0 -> BatteryPowerSource.Ac
      (pluggedRaw and BatteryManager.BATTERY_PLUGGED_USB) != 0 -> BatteryPowerSource.Usb
      (pluggedRaw and BatteryManager.BATTERY_PLUGGED_WIRELESS) != 0 -> BatteryPowerSource.Wireless
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        (pluggedRaw and BatteryManager.BATTERY_PLUGGED_DOCK) != 0 -> BatteryPowerSource.Dock
      else -> BatteryPowerSource.Battery
    }

    val healthRaw = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
      ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
    val health = when (healthRaw) {
      BatteryManager.BATTERY_HEALTH_GOOD -> BatteryHealthStatus.Good
      BatteryManager.BATTERY_HEALTH_OVERHEAT -> BatteryHealthStatus.Overheat
      BatteryManager.BATTERY_HEALTH_DEAD -> BatteryHealthStatus.Dead
      BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> BatteryHealthStatus.OverVoltage
      BatteryManager.BATTERY_HEALTH_COLD -> BatteryHealthStatus.Cold
      BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> BatteryHealthStatus.Failure
      else -> BatteryHealthStatus.Unknown
    }

    val technology = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)?.trim()?.takeIf { it.isNotEmpty() }

    val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
    val tempCelsius = if (tempTenths != Int.MIN_VALUE && tempTenths in -400..1500) {
      tempTenths / 10f
    } else {
      null
    }

    val rawVoltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
    val voltageVolts = when {
      rawVoltage > 100 -> rawVoltage / 1000f
      rawVoltage in 1..100 -> rawVoltage.toFloat()
      else -> null
    }

    val currentMa = readCurrentMilliAmpsSafely()

    return BatteryInfo(
      levelPercent = levelPercent,
      chargeStatus = chargeStatus,
      powerSource = powerSource,
      health = health,
      technology = technology,
      temperatureCelsius = tempCelsius,
      temperatureFormatted = tempCelsius?.let { String.format(polishLocale, "%.1f °C", it) },
      voltageVolts = voltageVolts,
      voltageFormatted = voltageVolts?.let { String.format(polishLocale, "%.2f V", it) },
      currentMilliAmps = currentMa,
      currentFormatted = currentMa?.let { ma ->
        val prefix = if (ma > 0) "+" else ""
        "$prefix$ma mA"
      },
    )
  }

  private fun readCurrentMilliAmpsSafely(): Int? {
    return runCatching {
      val manager = context.getSystemService(BatteryManager::class.java) ?: return null
      val rawMicroAmps = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
      if (rawMicroAmps == Int.MIN_VALUE) return null
      (rawMicroAmps / 1_000.0).roundToInt()
    }.getOrNull()
  }
}
