package com.gearsense.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.gearsense.app.data.BatteryChargeStatus
import com.gearsense.app.data.BatteryHealthStatus
import com.gearsense.app.data.BatteryInfo
import com.gearsense.app.data.BatteryPowerSource
import com.gearsense.app.data.BatteryRepository
import com.gearsense.app.data.SettingsRepository
import com.gearsense.app.data.TemperatureUnit
import com.gearsense.app.data.formatTemperatureForUnit
import com.gearsense.app.ui.components.BadgeType
import com.gearsense.app.ui.components.LiveLineChart
import com.gearsense.app.ui.components.MetricProgressRow
import com.gearsense.app.ui.components.MetricSectionCard
import com.gearsense.app.ui.components.ReadableInfoRow
import com.gearsense.app.ui.components.StatusBadge
import com.gearsense.app.ui.theme.GearSenseTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class BatteryUiState(
  val batteryInfo: BatteryInfo,
  val currentHistoryMa: List<Float> = emptyList(),
  val temperatureUnit: TemperatureUnit = TemperatureUnit.Celsius,
)

class BatteryViewModel(
  repository: BatteryRepository,
  settingsRepository: SettingsRepository,
) : ViewModel() {
  private val bufferLock = Any()
  private val currentHistoryBuffer = ArrayDeque<Float>(HISTORY_CAPACITY)

  private val initialInfo: BatteryInfo = repository.readSnapshot().also { snapshot ->
    appendCurrentSample(snapshot.currentMilliAmps)
  }

  @OptIn(ExperimentalCoroutinesApi::class)
  private val batteryInfoWithHistoryFlow = settingsRepository.settings
    .map { it.refreshInterval.intervalMs }
    .distinctUntilChanged()
    .flatMapLatest { pollIntervalMs ->
      repository.observeBatteryInfo(currentPollIntervalMs = pollIntervalMs)
    }
    .map { info ->
      info to appendCurrentSample(info.currentMilliAmps)
    }

  val uiState: StateFlow<BatteryUiState> = combine(
    batteryInfoWithHistoryFlow,
    settingsRepository.settings.map { it.temperatureUnit }.distinctUntilChanged(),
  ) { (info, historySnapshot), tempUnit ->
    BatteryUiState(
      batteryInfo = info,
      currentHistoryMa = historySnapshot,
      temperatureUnit = tempUnit,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 0L),
    initialValue = BatteryUiState(
      batteryInfo = initialInfo,
      currentHistoryMa = snapshotHistory(),
      temperatureUnit = settingsRepository.settings.value.temperatureUnit,
    ),
  )

  private fun appendCurrentSample(currentMa: Int?): List<Float> = synchronized(bufferLock) {
    if (currentMa != null) {
      if (currentHistoryBuffer.size >= HISTORY_CAPACITY) {
        currentHistoryBuffer.removeFirst()
      }
      currentHistoryBuffer.addLast(currentMa.toFloat())
    }
    currentHistoryBuffer.toList()
  }

  private fun snapshotHistory(): List<Float> = synchronized(bufferLock) {
    currentHistoryBuffer.toList()
  }

  fun clearHistory() {
    synchronized(bufferLock) {
      currentHistoryBuffer.clear()
    }
  }

  override fun onCleared() {
    clearHistory()
    super.onCleared()
  }

  companion object {
    const val HISTORY_CAPACITY = 60

    fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        val appContext = context.applicationContext
        BatteryViewModel(
          repository = BatteryRepository(appContext),
          settingsRepository = SettingsRepository.getInstance(appContext),
        )
      }
    }
  }
}

@Composable
fun BatteryScreen(
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val context = LocalContext.current
  val viewModel: BatteryViewModel = viewModel(
    factory = BatteryViewModel.factory(context),
  )
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  DisposableEffect(viewModel, context) {
    onDispose {
      if (context.findActivity()?.isChangingConfigurations != true) {
        viewModel.clearHistory()
      }
    }
  }

  BatteryScreenContent(
    batteryInfo = uiState.batteryInfo,
    currentHistoryMa = uiState.currentHistoryMa,
    temperatureUnit = uiState.temperatureUnit,
    modifier = modifier,
    onValueCopied = onValueCopied,
  )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

@Composable
private fun BatteryScreenContent(
  batteryInfo: BatteryInfo,
  currentHistoryMa: List<Float>,
  temperatureUnit: TemperatureUnit = TemperatureUnit.Celsius,
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val (statusLabel, statusBadgeType) = when (batteryInfo.chargeStatus) {
    BatteryChargeStatus.Charging -> stringResource(R.string.battery_status_charging) to BadgeType.Good
    BatteryChargeStatus.Full -> stringResource(R.string.battery_status_full) to BadgeType.Good
    BatteryChargeStatus.Discharging -> stringResource(R.string.battery_status_discharging) to BadgeType.Neutral
    BatteryChargeStatus.NotCharging -> stringResource(R.string.battery_status_not_charging) to BadgeType.Neutral
    BatteryChargeStatus.Unknown -> stringResource(R.string.value_unknown) to BadgeType.Neutral
  }

  val sourceLabel = when (batteryInfo.powerSource) {
    BatteryPowerSource.Ac -> stringResource(R.string.battery_source_ac)
    BatteryPowerSource.Usb -> stringResource(R.string.battery_source_usb)
    BatteryPowerSource.Wireless -> stringResource(R.string.battery_source_wireless)
    BatteryPowerSource.Dock -> stringResource(R.string.battery_source_dock)
    BatteryPowerSource.Battery -> stringResource(R.string.battery_source_battery)
  }

  val levelBadgeType = when {
    batteryInfo.levelPercent <= 15 && batteryInfo.chargeStatus != BatteryChargeStatus.Charging -> BadgeType.Warning
    batteryInfo.chargeStatus == BatteryChargeStatus.Charging || batteryInfo.levelPercent >= 50 -> BadgeType.Good
    else -> BadgeType.Neutral
  }

  val (healthLabel, healthBadgeType) = when (batteryInfo.health) {
    BatteryHealthStatus.Good -> stringResource(R.string.battery_health_good) to BadgeType.Good
    BatteryHealthStatus.Overheat -> stringResource(R.string.battery_health_overheat) to BadgeType.Warning
    BatteryHealthStatus.Dead -> stringResource(R.string.battery_health_dead) to BadgeType.Warning
    BatteryHealthStatus.OverVoltage -> stringResource(R.string.battery_health_over_voltage) to BadgeType.Warning
    BatteryHealthStatus.Cold -> stringResource(R.string.battery_health_cold) to BadgeType.Warning
    BatteryHealthStatus.Failure -> stringResource(R.string.battery_health_failure) to BadgeType.Warning
    BatteryHealthStatus.Unknown -> stringResource(R.string.value_unknown) to BadgeType.Neutral
  }

  val tempBadge: Pair<String, BadgeType>? = batteryInfo.temperatureCelsius?.let { tempC ->
    when {
      tempC >= 43f -> stringResource(R.string.battery_temp_high) to BadgeType.Warning
      tempC >= 38f -> stringResource(R.string.battery_temp_warm) to BadgeType.Neutral
      tempC <= 5f -> stringResource(R.string.battery_temp_cold) to BadgeType.Warning
      else -> stringResource(R.string.battery_temp_normal) to BadgeType.Good
    }
  }

  val currentDescription = when {
    batteryInfo.currentMilliAmps == null -> stringResource(R.string.battery_desc_current_neutral)
    batteryInfo.currentMilliAmps > 0 -> stringResource(R.string.battery_desc_current_charging)
    batteryInfo.currentMilliAmps < 0 -> stringResource(R.string.battery_desc_current_discharging)
    else -> stringResource(R.string.battery_desc_current_neutral)
  }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 600.dp)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .testTag("battery_screen"),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      MetricSectionCard(
        title = stringResource(R.string.battery_card_charge),
        icon = Icons.Rounded.BatteryChargingFull,
        headerBadge = {
          StatusBadge(
            text = statusLabel,
            type = statusBadgeType,
          )
        },
      ) {
        MetricProgressRow(
          label = stringResource(R.string.battery_progress_label),
          progress = batteryInfo.levelPercent / 100f,
          primaryText = stringResource(R.string.battery_progress_primary, batteryInfo.levelPercent),
          secondaryText = sourceLabel,
          badge = "${batteryInfo.levelPercent}%",
          badgeType = levelBadgeType,
        )
        ReadableInfoRow(
          label = stringResource(R.string.battery_label_status),
          value = statusLabel,
          badge = statusLabel,
          badgeType = statusBadgeType,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.battery_label_source),
          value = sourceLabel,
          onCopied = onValueCopied,
        )
      }

      val currentChartColor = when {
        batteryInfo.currentMilliAmps != null && batteryInfo.currentMilliAmps > 0 ->
          MaterialTheme.colorScheme.tertiary
        batteryInfo.currentMilliAmps != null && batteryInfo.currentMilliAmps < 0 ->
          MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.secondary
      }

      MetricSectionCard(
        title = stringResource(R.string.battery_card_current_history),
        icon = Icons.Rounded.ShowChart,
        headerBadge = {
          StatusBadge(
            text = stringResource(
              R.string.chart_samples_badge,
              currentHistoryMa.size,
              BatteryViewModel.HISTORY_CAPACITY,
            ),
            type = if (currentHistoryMa.isNotEmpty()) BadgeType.Good else BadgeType.Neutral,
          )
        },
      ) {
        LiveLineChart(
          values = currentHistoryMa,
          lineColor = currentChartColor,
          unit = "mA",
          minLabel = true,
          modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("battery_current_chart"),
        )
      }

      MetricSectionCard(
        title = stringResource(R.string.battery_card_diagnostics),
        icon = Icons.Rounded.Bolt,
        headerBadge = {
          StatusBadge(
            text = stringResource(R.string.badge_live),
            type = BadgeType.Good,
          )
        },
      ) {
        ReadableInfoRow(
          label = stringResource(R.string.battery_label_health),
          value = healthLabel,
          badge = healthLabel,
          badgeType = healthBadgeType,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.battery_label_technology),
          value = batteryInfo.technology ?: stringResource(R.string.value_unknown),
          onCopied = onValueCopied,
        )
        val formattedTemperature = batteryInfo.temperatureCelsius?.let { tempC ->
          formatTemperatureForUnit(tempC.toDouble(), temperatureUnit)
        } ?: stringResource(R.string.value_unavailable)
        val temperatureDescription = stringResource(
          if (temperatureUnit == TemperatureUnit.Fahrenheit) {
            R.string.battery_desc_temperature_f
          } else {
            R.string.battery_desc_temperature
          },
        )
        ReadableInfoRow(
          label = stringResource(R.string.battery_label_temperature),
          value = formattedTemperature,
          description = temperatureDescription,
          badge = tempBadge?.first,
          badgeType = tempBadge?.second ?: BadgeType.Neutral,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.battery_label_voltage),
          value = batteryInfo.voltageFormatted ?: stringResource(R.string.value_unavailable),
          description = stringResource(R.string.battery_desc_voltage),
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.battery_label_current),
          value = batteryInfo.currentFormatted ?: stringResource(R.string.value_unavailable),
          description = currentDescription,
          onCopied = onValueCopied,
        )
      }
    }
  }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun BatteryScreenPreview() {
  GearSenseTheme(dynamicColor = false) {
    BatteryScreenContent(
      batteryInfo = BatteryInfo(
        levelPercent = 82,
        chargeStatus = BatteryChargeStatus.Charging,
        powerSource = BatteryPowerSource.Ac,
        health = BatteryHealthStatus.Good,
        technology = "Li-ion",
        temperatureCelsius = 31.4f,
        temperatureFormatted = "31,4 °C",
        voltageVolts = 4.21f,
        voltageFormatted = "4,21 V",
        currentMilliAmps = 1480,
        currentFormatted = "+1480 mA",
      ),
      currentHistoryMa = listOf(1120f, 1280f, 1410f, 1390f, 1520f, 1490f, 1460f, 1480f),
    )
  }
}
