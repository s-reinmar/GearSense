package com.gearsense.app.data

import android.content.Context
import android.content.SharedPreferences
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class ThemeMode(val storageValue: String) {
  System("system"),
  Light("light"),
  Dark("dark"),
  Amoled("amoled");

  companion object {
    fun fromStorage(raw: String?): ThemeMode =
      entries.firstOrNull { it.storageValue == raw } ?: System
  }
}

enum class TemperatureUnit(val storageValue: String, val symbol: String) {
  Celsius("celsius", "°C"),
  Fahrenheit("fahrenheit", "°F");

  companion object {
    fun fromStorage(raw: String?): TemperatureUnit =
      entries.firstOrNull { it.storageValue == raw } ?: Celsius
  }
}

enum class RefreshInterval(val storageValue: String, val intervalMs: Long, val seconds: Int) {
  OneSecond("1s", 1_000L, 1),
  TwoSeconds("2s", 2_000L, 2),
  FiveSeconds("5s", 5_000L, 5);

  companion object {
    fun fromStorage(raw: String?): RefreshInterval =
      entries.firstOrNull { it.storageValue == raw } ?: TwoSeconds
  }
}

data class AppSettings(
  val themeMode: ThemeMode = ThemeMode.System,
  val dynamicColor: Boolean = true,
  val temperatureUnit: TemperatureUnit = TemperatureUnit.Celsius,
  val refreshInterval: RefreshInterval = RefreshInterval.TwoSeconds,
)

fun formatTemperatureForUnit(
  celsius: Double,
  unit: TemperatureUnit,
  locale: Locale = Locale.forLanguageTag("pl-PL"),
): String {
  return when (unit) {
    TemperatureUnit.Celsius -> String.format(locale, "%.1f °C", celsius)
    TemperatureUnit.Fahrenheit -> {
      val fahrenheit = celsius * 9.0 / 5.0 + 32.0
      String.format(locale, "%.1f °F", fahrenheit)
    }
  }
}

/**
 * Lightweight SharedPreferences-backed settings repository exposing a shared [StateFlow]
 * so theme, temperature unit, and refresh interval changes take effect immediately across the app.
 */
class SettingsRepository private constructor(
  private val prefs: SharedPreferences,
) {
  private val _settings = MutableStateFlow(readFromPrefs())
  val settings: StateFlow<AppSettings> = _settings.asStateFlow()

  fun setThemeMode(mode: ThemeMode) {
    prefs.edit().putString(KEY_THEME_MODE, mode.storageValue).apply()
    _settings.update { it.copy(themeMode = mode) }
  }

  fun setDynamicColor(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
    _settings.update { it.copy(dynamicColor = enabled) }
  }

  fun setTemperatureUnit(unit: TemperatureUnit) {
    prefs.edit().putString(KEY_TEMPERATURE_UNIT, unit.storageValue).apply()
    _settings.update { it.copy(temperatureUnit = unit) }
  }

  fun setRefreshInterval(interval: RefreshInterval) {
    prefs.edit().putString(KEY_REFRESH_INTERVAL, interval.storageValue).apply()
    _settings.update { it.copy(refreshInterval = interval) }
  }

  private fun readFromPrefs(): AppSettings {
    return AppSettings(
      themeMode = ThemeMode.fromStorage(prefs.getString(KEY_THEME_MODE, null)),
      dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, true),
      temperatureUnit = TemperatureUnit.fromStorage(prefs.getString(KEY_TEMPERATURE_UNIT, null)),
      refreshInterval = RefreshInterval.fromStorage(prefs.getString(KEY_REFRESH_INTERVAL, null)),
    )
  }

  companion object {
    private const val PREFS_NAME = "gearsense_settings"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_DYNAMIC_COLOR = "dynamic_color"
    private const val KEY_TEMPERATURE_UNIT = "temperature_unit"
    private const val KEY_REFRESH_INTERVAL = "refresh_interval"

    @Volatile
    private var instance: SettingsRepository? = null

    fun getInstance(context: Context): SettingsRepository {
      return instance ?: synchronized(this) {
        instance ?: SettingsRepository(
          context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
        ).also { created ->
          instance = created
        }
      }
    }
  }
}
