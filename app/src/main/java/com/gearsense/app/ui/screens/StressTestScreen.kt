package com.gearsense.app.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Build
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.gearsense.app.data.SafetyKillReason
import com.gearsense.app.data.SettingsRepository
import com.gearsense.app.data.StressTestDuration
import com.gearsense.app.data.StressTestEngine
import com.gearsense.app.data.StressTestPhase
import com.gearsense.app.data.StressTestSample
import com.gearsense.app.data.StressTestState
import com.gearsense.app.data.StressTestSummary
import com.gearsense.app.data.SystemThermalLevel
import com.gearsense.app.data.TemperatureUnit
import com.gearsense.app.data.celsiusToUnitValue
import com.gearsense.app.data.formatTemperatureForUnit
import com.gearsense.app.data.formatThroughput
import com.gearsense.app.ui.components.BadgeType
import com.gearsense.app.ui.components.LiveLineChart
import com.gearsense.app.ui.components.MetricSectionCard
import com.gearsense.app.ui.components.ReadableInfoRow
import com.gearsense.app.ui.components.StatusBadge
import com.gearsense.app.ui.theme.GearSenseTheme
import java.util.Locale
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StressTestUiState(
  val engineState: StressTestState = StressTestState(),
  val temperatureUnit: TemperatureUnit = TemperatureUnit.Celsius,
)

class StressTestViewModel(
  private val engine: StressTestEngine,
  settingsRepository: SettingsRepository,
) : ViewModel() {

  val uiState: StateFlow<StressTestUiState> = combine(
    engine.state,
    settingsRepository.settings.map { it.temperatureUnit }.distinctUntilChanged(),
  ) { engineState, tempUnit ->
    StressTestUiState(
      engineState = engineState,
      temperatureUnit = tempUnit,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000L),
    initialValue = StressTestUiState(
      engineState = engine.state.value,
      temperatureUnit = settingsRepository.settings.value.temperatureUnit,
    ),
  )

  fun refreshIdleTelemetry() {
    viewModelScope.launch {
      engine.refreshIdleTelemetry()
    }
  }

  fun selectDuration(duration: StressTestDuration) {
    engine.selectDuration(duration)
  }

  fun toggleRun() {
    if (engine.state.value.phase == StressTestPhase.Running) {
      engine.stopByUser()
    } else {
      engine.start(viewModelScope)
    }
  }

  fun stopDueToBackground() {
    engine.stopDueToBackground()
  }

  override fun onCleared() {
    engine.release()
    super.onCleared()
  }

  companion object {
    fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        val appContext = context.applicationContext
        StressTestViewModel(
          engine = StressTestEngine(appContext),
          settingsRepository = SettingsRepository.getInstance(appContext),
        )
      }
    }
  }
}

@Composable
fun StressTestScreen(
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val context = LocalContext.current
  val activity = remember(context) { context.findActivity() }
  val lifecycleOwner = LocalLifecycleOwner.current
  val viewModel: StressTestViewModel = viewModel(
    factory = StressTestViewModel.factory(context),
  )
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val isRunning = uiState.engineState.phase == StressTestPhase.Running

  LaunchedEffect(Unit) {
    viewModel.refreshIdleTelemetry()
  }

  // Keep screen awake strictly while stress test is actively running
  DisposableEffect(activity, isRunning) {
    val window = activity?.window
    if (isRunning && window != null) {
      window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    onDispose {
      window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
  }

  // Immediately cancel load coroutines if user leaves the screen or locks the phone
  DisposableEffect(lifecycleOwner, viewModel) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> viewModel.stopDueToBackground()
        Lifecycle.Event.ON_RESUME -> viewModel.refreshIdleTelemetry()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      viewModel.stopDueToBackground()
    }
  }

  StressTestScreenContent(
    uiState = uiState,
    onSelectDuration = viewModel::selectDuration,
    onToggleRun = viewModel::toggleRun,
    onValueCopied = onValueCopied,
    modifier = modifier,
  )
}

@Composable
private fun StressTestScreenContent(
  uiState: StressTestUiState,
  onSelectDuration: (StressTestDuration) -> Unit,
  onToggleRun: () -> Unit,
  onValueCopied: ((String) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val state = uiState.engineState
  val tempUnit = uiState.temperatureUnit
  val isRunning = state.phase == StressTestPhase.Running

  val performanceSeries = remember(state.samples, state.peakKOpsPerSecond) {
    val peak = state.peakKOpsPerSecond
    if (peak <= 0f) {
      emptyList()
    } else {
      state.samples.map { sample ->
        ((sample.kOpsPerSecond / peak) * 100f).coerceIn(0f, 100f)
      }
    }
  }

  val temperatureSeries = remember(state.samples, tempUnit) {
    state.samples.mapNotNull { sample ->
      sample.batteryTempCelsius?.let { tempC -> celsiusToUnitValue(tempC, tempUnit) }
    }
  }

  val (phaseBadgeText, phaseBadgeType) = when (state.phase) {
    StressTestPhase.Idle -> stringResource(R.string.stress_status_idle) to BadgeType.Neutral
    StressTestPhase.Running -> stringResource(
      R.string.stress_status_running_threads,
      state.workerThreadCount,
    ) to BadgeType.Warning
    StressTestPhase.Completed -> stringResource(R.string.stress_status_completed) to BadgeType.Good
    StressTestPhase.StoppedByUser -> stringResource(R.string.stress_status_stopped) to BadgeType.Neutral
    StressTestPhase.StoppedBySafety -> stringResource(R.string.stress_status_safety_stop) to BadgeType.Warning
    StressTestPhase.StoppedByBackground -> stringResource(R.string.stress_status_background_stop) to BadgeType.Neutral
  }

  val (thermalLabel, thermalBadgeType) = thermalStatusPresentation(state.currentThermalLevel)

  val tempChartColor = when {
    (state.currentBatteryTempCelsius ?: 0f) >= 43f -> MaterialTheme.colorScheme.error
    (state.currentBatteryTempCelsius ?: 0f) >= 38f -> MaterialTheme.colorScheme.secondary
    else -> MaterialTheme.colorScheme.tertiary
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
        .testTag("stress_test_screen"),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      StressControlCard(
        state = state,
        temperatureUnit = tempUnit,
        phaseBadgeText = phaseBadgeText,
        phaseBadgeType = phaseBadgeType,
        onSelectDuration = onSelectDuration,
        onToggleRun = onToggleRun,
      )

      AnimatedVisibility(
        visible = state.phase == StressTestPhase.StoppedBySafety && state.safetyReason != null,
        enter = fadeIn(),
        exit = fadeOut(),
      ) {
        state.safetyReason?.let { reason ->
          SafetyKillWarningBanner(
            reason = reason,
            temperatureUnit = tempUnit,
          )
        }
      }

      AnimatedVisibility(
        visible = state.phase == StressTestPhase.StoppedByBackground,
        enter = fadeIn(),
        exit = fadeOut(),
      ) {
        BackgroundStopBanner()
      }

      LiveTelemetryTilesRow(
        remainingSeconds = state.remainingSeconds,
        thermalLabel = thermalLabel,
        thermalBadgeType = thermalBadgeType,
        currentMa = state.currentCurrentMa,
      )

      MetricSectionCard(
        title = stringResource(R.string.stress_chart_perf_title),
        icon = Icons.Rounded.Speed,
        headerBadge = {
          val perfBadgeText = if (state.currentKOpsPerSecond > 0f) {
            formatThroughput(state.currentKOpsPerSecond)
          } else {
            stringResource(R.string.stress_chart_perf_unit_badge)
          }
          StatusBadge(
            text = perfBadgeText,
            type = when {
              !isRunning && performanceSeries.isEmpty() -> BadgeType.Neutral
              state.currentPerformancePercent >= 85f -> BadgeType.Good
              state.currentPerformancePercent >= 70f -> BadgeType.Neutral
              else -> BadgeType.Warning
            },
          )
        },
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          LiveLineChart(
            values = performanceSeries,
            lineColor = MaterialTheme.colorScheme.primary,
            unit = "%",
            minLabel = true,
            modifier = Modifier.testTag("stress_perf_chart"),
          )
          Text(
            text = stringResource(R.string.stress_chart_perf_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      MetricSectionCard(
        title = stringResource(R.string.stress_chart_temp_title),
        icon = Icons.Rounded.DeviceThermostat,
        headerBadge = {
          val tempText = state.currentBatteryTempCelsius?.let { tempC ->
            formatTemperatureForUnit(tempC.toDouble(), tempUnit)
          } ?: stringResource(R.string.value_unavailable)
          val tempBadgeType = when {
            state.currentBatteryTempCelsius == null -> BadgeType.Neutral
            state.currentBatteryTempCelsius >= 43f -> BadgeType.Warning
            state.currentBatteryTempCelsius >= 38f -> BadgeType.Neutral
            else -> BadgeType.Good
          }
          StatusBadge(text = tempText, type = tempBadgeType)
        },
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          LiveLineChart(
            values = temperatureSeries,
            lineColor = tempChartColor,
            unit = tempUnit.symbol,
            minLabel = true,
            modifier = Modifier.testTag("stress_temp_chart"),
          )
          Text(
            text = stringResource(
              R.string.stress_chart_temp_desc,
              formatTemperatureForUnit(StressTestEngine.SAFETY_MAX_BATTERY_TEMP_C.toDouble(), tempUnit),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      state.summary?.let { summary ->
        StressSummaryCard(
          summary = summary,
          temperatureUnit = tempUnit,
          onValueCopied = onValueCopied,
          onCopyFullSummary = { formattedSummary ->
            val clipboard = context.getSystemService(ClipboardManager::class.java)
            clipboard?.setPrimaryClip(
              ClipData.newPlainText(
                context.getString(R.string.stress_summary_clipboard_label),
                formattedSummary,
              ),
            )
            val feedbackText = context.getString(R.string.stress_summary_copied_short)
            if (onValueCopied != null) {
              onValueCopied(feedbackText)
            } else if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
              Toast.makeText(
                context,
                context.getString(R.string.copied_to_clipboard, feedbackText),
                Toast.LENGTH_SHORT,
              ).show()
            }
          },
        )
      }

      Spacer(modifier = Modifier.height(8.dp))
    }
  }
}

@Composable
private fun StressControlCard(
  state: StressTestState,
  temperatureUnit: TemperatureUnit,
  phaseBadgeText: String,
  phaseBadgeType: BadgeType,
  onSelectDuration: (StressTestDuration) -> Unit,
  onToggleRun: () -> Unit,
) {
  val isRunning = state.phase == StressTestPhase.Running
  val progress = if (state.selectedDuration.totalSeconds > 0) {
    (state.elapsedSeconds.toFloat() / state.selectedDuration.totalSeconds.toFloat()).coerceIn(0f, 1f)
  } else {
    0f
  }

  MetricSectionCard(
    title = stringResource(R.string.stress_card_control_title),
    icon = Icons.Rounded.Bolt,
    headerBadge = {
      StatusBadge(
        text = phaseBadgeText,
        type = phaseBadgeType,
      )
    },
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.Shield,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = stringResource(
              R.string.stress_safety_policy_note,
              state.workerThreadCount,
              formatTemperatureForUnit(StressTestEngine.SAFETY_MAX_BATTERY_TEMP_C.toDouble(), temperatureUnit),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
          )
        }
      }

      Text(
        text = stringResource(R.string.stress_duration_label),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        StressTestDuration.entries.forEach { duration ->
          val selected = state.selectedDuration == duration
          FilterChip(
            selected = selected,
            onClick = { onSelectDuration(duration) },
            enabled = !isRunning,
            label = {
              Text(
                text = stringResource(R.string.stress_duration_minutes, duration.minutes),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            },
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("stress_duration_${duration.minutes}m"),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.Timer,
            contentDescription = null,
            tint = if (isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = stringResource(R.string.stress_tile_remaining),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Text(
          text = "${formatCountdown(state.remainingSeconds)} / ${formatCountdown(state.selectedDuration.totalSeconds)}",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = if (isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.testTag("stress_control_countdown"),
        )
      }

      LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier
          .fillMaxWidth()
          .height(8.dp)
          .clip(RoundedCornerShape(999.dp))
          .testTag("stress_progress_bar"),
        color = if (isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        strokeCap = StrokeCap.Round,
      )

      Button(
        onClick = onToggleRun,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 52.dp)
          .testTag("stress_test_toggle_button"),
        shape = RoundedCornerShape(14.dp),
        colors = if (isRunning) {
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
          )
        } else {
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          )
        },
      ) {
        Icon(
          imageVector = if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
          contentDescription = null,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = stringResource(
            if (isRunning) R.string.stress_action_stop else R.string.stress_action_start,
          ),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}

@Composable
private fun SafetyKillWarningBanner(
  reason: SafetyKillReason,
  temperatureUnit: TemperatureUnit,
) {
  val detailMessage = when (reason) {
    is SafetyKillReason.BatteryOverheat -> stringResource(
      R.string.stress_safety_reason_battery,
      formatTemperatureForUnit(reason.temperatureCelsius.toDouble(), temperatureUnit),
      formatTemperatureForUnit(reason.thresholdCelsius.toDouble(), temperatureUnit),
    )
    is SafetyKillReason.SystemThermalThrottle -> {
      val (levelText, _) = thermalStatusPresentation(reason.thermalLevel)
      stringResource(R.string.stress_safety_reason_thermal, levelText)
    }
  }

  Card(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("stress_safety_kill_banner"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.errorContainer,
    ),
    border = BorderStroke(
      width = 1.dp,
      color = MaterialTheme.colorScheme.error.copy(alpha = 0.5f),
    ),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Icon(
        imageVector = Icons.Rounded.WarningAmber,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.size(24.dp),
      )
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = stringResource(R.string.stress_safety_banner_title),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onErrorContainer,
        )
        Text(
          text = detailMessage,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onErrorContainer,
        )
      }
    }
  }
}

@Composable
private fun BackgroundStopBanner() {
  Card(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("stress_background_stop_banner"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ),
    border = BorderStroke(
      width = 1.dp,
      color = MaterialTheme.colorScheme.outlineVariant,
    ),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Rounded.PauseCircleOutline,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(22.dp),
      )
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = stringResource(R.string.stress_bg_banner_title),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = stringResource(R.string.stress_bg_banner_desc),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun LiveTelemetryTilesRow(
  remainingSeconds: Int,
  thermalLabel: String,
  thermalBadgeType: BadgeType,
  currentMa: Int?,
) {
  val currentDisplay = currentMa?.let { ma ->
    val prefix = if (ma > 0) "+" else ""
    "$prefix$ma mA"
  } ?: stringResource(R.string.value_unavailable)

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      TelemetryCompactTile(
        title = stringResource(R.string.stress_tile_remaining),
        value = formatCountdown(remainingSeconds),
        icon = Icons.Rounded.Timer,
        modifier = Modifier
          .weight(1f)
          .testTag("stress_tile_remaining"),
      )

      TelemetryCompactTile(
        title = stringResource(R.string.stress_tile_current_draw),
        value = currentDisplay,
        icon = Icons.Rounded.Bolt,
        modifier = Modifier
          .weight(1f)
          .testTag("stress_tile_current"),
      )
    }

    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("stress_tile_thermal_status"),
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(
        width = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
      ),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Rounded.DeviceThermostat,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = stringResource(R.string.stress_tile_thermal_status),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        StatusBadge(
          text = thermalLabel,
          type = thermalBadgeType,
        )
      }
    }
  }
}

@Composable
private fun TelemetryCompactTile(
  title: String,
  value: String,
  icon: ImageVector,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.heightIn(min = 80.dp),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(
      width = 1.dp,
      color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
    ),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = title,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun StressSummaryCard(
  summary: StressTestSummary,
  temperatureUnit: TemperatureUnit,
  onValueCopied: ((String) -> Unit)?,
  onCopyFullSummary: (String) -> Unit,
) {
  val polishLocale = remember { Locale.forLanguageTag("pl-PL") }
  val stabilityFormatted = String.format(polishLocale, "%.1f%%", summary.stabilityPercent)
  val stabilityBadgeType = when {
    summary.stabilityPercent >= 85f -> BadgeType.Good
    summary.stabilityPercent >= 70f -> BadgeType.Neutral
    else -> BadgeType.Warning
  }
  val stabilityBadgeLabel = when {
    summary.stabilityPercent >= 85f -> stringResource(R.string.stress_stability_high)
    summary.stabilityPercent >= 70f -> stringResource(R.string.stress_stability_moderate)
    else -> stringResource(R.string.stress_stability_throttled)
  }

  val peakFormatted = formatThroughput(summary.peakKOpsPerSecond, polishLocale)
  val avgFormatted = formatThroughput(summary.averageKOpsPerSecond, polishLocale)
  val minFormatted = formatThroughput(summary.minKOpsPerSecond, polishLocale)
  val maxTempFormatted = summary.maxBatteryTempCelsius?.let { tempC ->
    formatTemperatureForUnit(tempC.toDouble(), temperatureUnit, polishLocale)
  } ?: stringResource(R.string.value_unavailable)
  val peakCurrentFormatted = summary.peakCurrentDrawMa?.let { ma -> "$ma mA" }
    ?: stringResource(R.string.value_unavailable)

  val stabilityDesc = if (summary.usedLastWindowForStability) {
    stringResource(R.string.stress_summary_stability_desc_window)
  } else {
    stringResource(R.string.stress_summary_stability_desc_min)
  }

  val clipboardReport = stringResource(
    R.string.stress_summary_copy_template,
    Build.MODEL,
    summary.workerThreadCount,
    formatCountdown(summary.elapsedSeconds),
    formatCountdown(summary.plannedSeconds),
    stabilityFormatted,
    peakFormatted,
    avgFormatted,
    minFormatted,
    maxTempFormatted,
    peakCurrentFormatted,
  )

  MetricSectionCard(
    title = stringResource(R.string.stress_summary_card_title),
    icon = Icons.Rounded.Assessment,
    modifier = Modifier.testTag("stress_summary_card"),
    headerBadge = {
      StatusBadge(
        text = stringResource(R.string.stress_summary_badge_stability, stabilityFormatted),
        type = stabilityBadgeType,
      )
    },
  ) {
    ReadableInfoRow(
      label = stringResource(R.string.stress_summary_label_stability),
      value = stabilityFormatted,
      description = stabilityDesc,
      badge = stabilityBadgeLabel,
      badgeType = stabilityBadgeType,
      onCopied = onValueCopied,
    )

    ReadableInfoRow(
      label = stringResource(R.string.stress_summary_label_peak),
      value = peakFormatted,
      onCopied = onValueCopied,
    )

    ReadableInfoRow(
      label = stringResource(R.string.stress_summary_label_average),
      value = avgFormatted,
      onCopied = onValueCopied,
    )

    ReadableInfoRow(
      label = stringResource(R.string.stress_summary_label_min),
      value = minFormatted,
      onCopied = onValueCopied,
    )

    ReadableInfoRow(
      label = stringResource(R.string.stress_summary_label_max_temp),
      value = maxTempFormatted,
      badgeType = if ((summary.maxBatteryTempCelsius ?: 0f) >= 43f) BadgeType.Warning else BadgeType.Good,
      onCopied = onValueCopied,
    )

    ReadableInfoRow(
      label = stringResource(R.string.stress_summary_label_peak_current),
      value = peakCurrentFormatted,
      onCopied = onValueCopied,
    )

    FilledTonalButton(
      onClick = { onCopyFullSummary(clipboardReport) },
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp)
        .heightIn(min = 48.dp)
        .testTag("stress_test_copy_summary_button"),
      shape = RoundedCornerShape(14.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.ContentCopy,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = stringResource(R.string.stress_summary_copy_action),
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

@Composable
private fun thermalStatusPresentation(level: SystemThermalLevel): Pair<String, BadgeType> {
  return when (level) {
    SystemThermalLevel.Optimal -> stringResource(R.string.thermal_status_none) to BadgeType.Good
    SystemThermalLevel.Light -> stringResource(R.string.thermal_status_light) to BadgeType.Neutral
    SystemThermalLevel.Moderate -> stringResource(R.string.thermal_status_moderate) to BadgeType.Warning
    SystemThermalLevel.Severe -> stringResource(R.string.thermal_status_severe) to BadgeType.Warning
    SystemThermalLevel.Critical -> stringResource(R.string.thermal_status_critical) to BadgeType.Warning
    SystemThermalLevel.Emergency -> stringResource(R.string.thermal_status_emergency) to BadgeType.Warning
    SystemThermalLevel.Shutdown -> stringResource(R.string.thermal_status_shutdown) to BadgeType.Warning
    SystemThermalLevel.UnsupportedApi -> stringResource(R.string.thermal_status_legacy) to BadgeType.Neutral
  }
}

private fun formatCountdown(seconds: Int): String {
  val safe = seconds.coerceAtLeast(0)
  val mins = safe / 60
  val secs = safe % 60
  return String.format(Locale.ROOT, "%02d:%02d", mins, secs)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

@Preview(name = "Stress Test Light", showBackground = true)
@Preview(name = "Stress Test Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun StressTestScreenPreview() {
  val sampleList = listOf(
    StressTestSample(1, 1420f, 32.1f, -920, SystemThermalLevel.Optimal),
    StressTestSample(2, 1460f, 32.8f, -1180, SystemThermalLevel.Optimal),
    StressTestSample(3, 1445f, 33.7f, -1350, SystemThermalLevel.Light),
    StressTestSample(4, 1380f, 35.0f, -1410, SystemThermalLevel.Light),
    StressTestSample(5, 1290f, 36.4f, -1480, SystemThermalLevel.Moderate),
    StressTestSample(6, 1240f, 37.5f, -1390, SystemThermalLevel.Moderate),
  )
  GearSenseTheme(dynamicColor = false) {
    StressTestScreenContent(
      uiState = StressTestUiState(
        engineState = StressTestState(
          phase = StressTestPhase.Completed,
          selectedDuration = StressTestDuration.ThreeMinutes,
          workerThreadCount = 8,
          elapsedSeconds = 180,
          remainingSeconds = 0,
          currentKOpsPerSecond = 1240f,
          peakKOpsPerSecond = 1460f,
          currentPerformancePercent = 84.9f,
          currentBatteryTempCelsius = 37.5f,
          currentCurrentMa = -1390,
          currentThermalLevel = SystemThermalLevel.Moderate,
          samples = sampleList,
          summary = StressTestSummary(
            stabilityPercent = 84.9f,
            usedLastWindowForStability = true,
            peakKOpsPerSecond = 1460f,
            averageKOpsPerSecond = 1372.5f,
            minKOpsPerSecond = 1240f,
            maxBatteryTempCelsius = 37.5f,
            peakCurrentDrawMa = 1480,
            elapsedSeconds = 180,
            plannedSeconds = 180,
            workerThreadCount = 8,
            endReason = StressTestPhase.Completed,
            safetyReason = null,
          ),
        ),
        temperatureUnit = TemperatureUnit.Celsius,
      ),
      onSelectDuration = {},
      onToggleRun = {},
    )
  }
}
