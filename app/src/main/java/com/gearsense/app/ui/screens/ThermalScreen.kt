package com.gearsense.app.ui.screens

import android.content.Context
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
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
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
import com.gearsense.app.data.SettingsRepository
import com.gearsense.app.data.SystemThermalLevel
import com.gearsense.app.data.TemperatureUnit
import com.gearsense.app.data.ThermalInfo
import com.gearsense.app.data.ThermalRepository
import com.gearsense.app.data.ThermalZoneCategory
import com.gearsense.app.data.ThermalZoneReading
import com.gearsense.app.data.formatTemperatureForUnit
import com.gearsense.app.ui.components.BadgeType
import com.gearsense.app.ui.components.LiveMetricTileGrid
import com.gearsense.app.ui.components.LiveMetricTileItem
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

data class ThermalUiState(
  val thermalInfo: ThermalInfo? = null,
  val temperatureUnit: TemperatureUnit = TemperatureUnit.Celsius,
)

class ThermalViewModel(
  repository: ThermalRepository,
  settingsRepository: SettingsRepository,
) : ViewModel() {
  @OptIn(ExperimentalCoroutinesApi::class)
  private val thermalInfoFlow = settingsRepository.settings
    .map { it.refreshInterval.intervalMs }
    .distinctUntilChanged()
    .flatMapLatest { intervalMs ->
      repository.observeThermalInfo(pollIntervalMs = intervalMs)
    }

  val uiState: StateFlow<ThermalUiState> = combine(
    thermalInfoFlow,
    settingsRepository.settings.map { it.temperatureUnit }.distinctUntilChanged(),
  ) { info, tempUnit ->
    ThermalUiState(
      thermalInfo = info,
      temperatureUnit = tempUnit,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000L),
    initialValue = ThermalUiState(
      temperatureUnit = settingsRepository.settings.value.temperatureUnit,
    ),
  )

  companion object {
    fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        val appContext = context.applicationContext
        ThermalViewModel(
          repository = ThermalRepository(appContext),
          settingsRepository = SettingsRepository.getInstance(appContext),
        )
      }
    }
  }
}

@Composable
fun ThermalScreen(
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val context = LocalContext.current
  val viewModel: ThermalViewModel = viewModel(
    factory = ThermalViewModel.factory(context),
  )
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  val current = uiState.thermalInfo
  if (current == null) {
    Box(
      modifier = modifier.fillMaxSize(),
      contentAlignment = Alignment.Center,
    ) {
      CircularProgressIndicator()
    }
  } else {
    ThermalScreenContent(
      thermalInfo = current,
      temperatureUnit = uiState.temperatureUnit,
      modifier = modifier,
      onValueCopied = onValueCopied,
    )
  }
}

@Composable
private fun ThermalScreenContent(
  thermalInfo: ThermalInfo,
  temperatureUnit: TemperatureUnit = TemperatureUnit.Celsius,
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val (statusLabel, statusDesc, statusBadgeType) = when (thermalInfo.systemLevel) {
    SystemThermalLevel.Optimal -> Triple(
      stringResource(R.string.thermal_status_none),
      stringResource(R.string.thermal_status_none_desc),
      BadgeType.Good,
    )
    SystemThermalLevel.Light -> Triple(
      stringResource(R.string.thermal_status_light),
      stringResource(R.string.thermal_status_light_desc),
      BadgeType.Neutral,
    )
    SystemThermalLevel.Moderate -> Triple(
      stringResource(R.string.thermal_status_moderate),
      stringResource(R.string.thermal_status_moderate_desc),
      BadgeType.Warning,
    )
    SystemThermalLevel.Severe -> Triple(
      stringResource(R.string.thermal_status_severe),
      stringResource(R.string.thermal_status_severe_desc),
      BadgeType.Warning,
    )
    SystemThermalLevel.Critical -> Triple(
      stringResource(R.string.thermal_status_critical),
      stringResource(R.string.thermal_status_critical_desc),
      BadgeType.Warning,
    )
    SystemThermalLevel.Emergency -> Triple(
      stringResource(R.string.thermal_status_emergency),
      stringResource(R.string.thermal_status_emergency_desc),
      BadgeType.Warning,
    )
    SystemThermalLevel.Shutdown -> Triple(
      stringResource(R.string.thermal_status_shutdown),
      stringResource(R.string.thermal_status_shutdown_desc),
      BadgeType.Warning,
    )
    SystemThermalLevel.UnsupportedApi -> Triple(
      stringResource(R.string.thermal_status_legacy),
      stringResource(R.string.thermal_status_legacy_desc),
      BadgeType.Neutral,
    )
  }

  val zoneTiles = thermalInfo.zones.map { zone ->
    val warningThreshold = when (zone.category) {
      ThermalZoneCategory.Battery, ThermalZoneCategory.Chassis -> 43.0
      else -> 58.0
    }
    val warmThreshold = when (zone.category) {
      ThermalZoneCategory.Battery, ThermalZoneCategory.Chassis -> 37.0
      else -> 45.0
    }
    val tileStatus = when {
      zone.temperatureCelsius >= warningThreshold -> BadgeType.Warning
      zone.temperatureCelsius >= warmThreshold -> BadgeType.Neutral
      else -> BadgeType.Good
    }
    val normalizedHeat = ((zone.temperatureCelsius - 20.0) / 60.0).toFloat().coerceIn(0.05f, 1f)

    LiveMetricTileItem(
      id = zone.id,
      title = zone.displayName,
      value = formatTemperatureForUnit(zone.temperatureCelsius, temperatureUnit),
      subtitle = zone.technicalName,
      progress = normalizedHeat,
      status = tileStatus,
    )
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
        .testTag("thermal_screen"),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      MetricSectionCard(
        title = stringResource(R.string.thermal_card_status),
        icon = Icons.Rounded.Thermostat,
        headerBadge = {
          StatusBadge(
            text = statusLabel,
            type = statusBadgeType,
          )
        },
      ) {
        ReadableInfoRow(
          label = stringResource(R.string.thermal_label_api_status),
          value = statusLabel,
          description = statusDesc,
          badge = statusLabel,
          badgeType = statusBadgeType,
          onCopied = onValueCopied,
        )
      }

      MetricSectionCard(
        title = stringResource(R.string.thermal_card_zones),
        icon = Icons.Rounded.DeviceThermostat,
        headerBadge = {
          StatusBadge(
            text = stringResource(R.string.thermal_zones_count, thermalInfo.zones.size),
            type = if (thermalInfo.zones.isNotEmpty()) BadgeType.Good else BadgeType.Neutral,
          )
        },
      ) {
        if (zoneTiles.isNotEmpty()) {
          LiveMetricTileGrid(
            items = zoneTiles,
            onTileCopied = onValueCopied,
          )
        }

        if (!thermalInfo.isSysfsAccessible) {
          if (zoneTiles.isEmpty()) {
            ReadableInfoRow(
              label = stringResource(R.string.thermal_zones_empty_label),
              value = stringResource(R.string.thermal_zones_empty_value),
              description = stringResource(R.string.thermal_zones_empty_desc),
              badge = stringResource(R.string.cpu_sysfs_restricted_badge),
              badgeType = BadgeType.Neutral,
              onCopied = onValueCopied,
            )
          } else {
            ReadableInfoRow(
              label = stringResource(R.string.thermal_zones_partial_label),
              value = stringResource(R.string.thermal_zones_partial_value),
              description = stringResource(R.string.thermal_zones_partial_desc),
              badge = stringResource(R.string.cpu_sysfs_restricted_badge),
              badgeType = BadgeType.Neutral,
              onCopied = onValueCopied,
            )
          }
        }
      }
    }
  }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun ThermalScreenPreview() {
  GearSenseTheme(dynamicColor = false) {
    ThermalScreenContent(
      thermalInfo = ThermalInfo(
        systemLevel = SystemThermalLevel.Optimal,
        isSysfsAccessible = true,
        zones = listOf(
          ThermalZoneReading("tz0", "Procesor", "cpu-0-0", ThermalZoneCategory.Processor, 41.2, "41,2 °C"),
          ThermalZoneReading("tz1", "GPU", "gpu-usr", ThermalZoneCategory.Gpu, 38.6, "38,6 °C"),
          ThermalZoneReading("tz2", "Bateria", "battery", ThermalZoneCategory.Battery, 31.4, "31,4 °C"),
          ThermalZoneReading("tz3", "Obudowa", "virtual-skin", ThermalZoneCategory.Chassis, 33.1, "33,1 °C"),
        ),
      ),
    )
  }
}
