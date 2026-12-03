package com.gearsense.app.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.gearsense.app.data.SensorCategory
import com.gearsense.app.data.SensorItemInfo
import com.gearsense.app.data.SensorsRepository
import com.gearsense.app.data.SensorsState
import com.gearsense.app.data.TriAxisSample
import com.gearsense.app.ui.components.BadgeType
import com.gearsense.app.ui.components.MetricSectionCard
import com.gearsense.app.ui.components.MultiAxisLiveChart
import com.gearsense.app.ui.components.ReadableInfoRow
import com.gearsense.app.ui.components.StatusBadge
import com.gearsense.app.ui.theme.GearSenseTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class TriAxisChartUiState(
  val xValues: List<Float> = emptyList(),
  val yValues: List<Float> = emptyList(),
  val zValues: List<Float> = emptyList(),
  val isPaused: Boolean = false,
)

class SensorsViewModel(
  private val repository: SensorsRepository,
) : ViewModel() {
  // stopTimeoutMillis = 0L guarantees immediate sensor listener unregistration on leaving RESUMED.
  val uiState: StateFlow<SensorsState> = repository
    .observeSensors(uiUpdateIntervalMs = 350L)
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 0L),
      initialValue = repository.readStaticSnapshot(),
    )

  private val _expandedSensorIds = MutableStateFlow<Set<String>>(emptySet())
  val expandedSensorIds: StateFlow<Set<String>> = _expandedSensorIds.asStateFlow()

  private val sessionsLock = Any()
  private val chartSessions = HashMap<String, SensorChartSession>()

  private inner class SensorChartSession(
    private val sensorId: String,
  ) {
    private val bufferLock = Any()
    private val xBuffer = ArrayDeque<Float>(CHART_HISTORY_CAPACITY)
    private val yBuffer = ArrayDeque<Float>(CHART_HISTORY_CAPACITY)
    private val zBuffer = ArrayDeque<Float>(CHART_HISTORY_CAPACITY)
    private val pausedFlow = MutableStateFlow(false)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<TriAxisChartUiState> = pausedFlow
      .flatMapLatest { paused ->
        if (paused) {
          flowOf(buildSnapshot(isPaused = true))
        } else {
          repository
            .observeTriAxisSensor(
              sensorId = sensorId,
              throttleIntervalMs = CHART_THROTTLE_MS,
            )
            .map { sample ->
              appendSample(sample)
              buildSnapshot(isPaused = false)
            }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 0L),
        initialValue = TriAxisChartUiState(),
      )

    fun togglePause() {
      pausedFlow.value = !pausedFlow.value
    }

    fun pause() {
      pausedFlow.value = true
    }

    fun clear() {
      pausedFlow.value = true
      synchronized(bufferLock) {
        xBuffer.clear()
        yBuffer.clear()
        zBuffer.clear()
      }
    }

    private fun appendSample(sample: TriAxisSample) = synchronized(bufferLock) {
      if (xBuffer.size >= CHART_HISTORY_CAPACITY) xBuffer.removeFirst()
      if (yBuffer.size >= CHART_HISTORY_CAPACITY) yBuffer.removeFirst()
      if (zBuffer.size >= CHART_HISTORY_CAPACITY) zBuffer.removeFirst()
      xBuffer.addLast(sample.x)
      yBuffer.addLast(sample.y)
      zBuffer.addLast(sample.z)
    }

    private fun buildSnapshot(isPaused: Boolean): TriAxisChartUiState = synchronized(bufferLock) {
      TriAxisChartUiState(
        xValues = xBuffer.toList(),
        yValues = yBuffer.toList(),
        zValues = zBuffer.toList(),
        isPaused = isPaused,
      )
    }
  }

  fun toggleSensorExpanded(sensorId: String) {
    val wasExpanded = sensorId in _expandedSensorIds.value
    if (wasExpanded) {
      _expandedSensorIds.update { it - sensorId }
      synchronized(sessionsLock) {
        chartSessions[sensorId]?.pause()
      }
    } else {
      synchronized(sessionsLock) {
        chartSessions.getOrPut(sensorId) { SensorChartSession(sensorId) }
      }
      _expandedSensorIds.update { it + sensorId }
    }
  }

  fun chartStateFor(sensorId: String): StateFlow<TriAxisChartUiState> = synchronized(sessionsLock) {
    chartSessions.getOrPut(sensorId) { SensorChartSession(sensorId) }.state
  }

  fun toggleChartPause(sensorId: String) {
    synchronized(sessionsLock) {
      chartSessions[sensorId]?.togglePause()
    }
  }

  fun releaseSessionIfCollapsed(sensorId: String) {
    if (sensorId in _expandedSensorIds.value) return
    synchronized(sessionsLock) {
      chartSessions.remove(sensorId)?.clear()
    }
  }

  fun clearAllCharts() {
    _expandedSensorIds.value = emptySet()
    synchronized(sessionsLock) {
      chartSessions.values.forEach { it.clear() }
      chartSessions.clear()
    }
  }

  override fun onCleared() {
    clearAllCharts()
    super.onCleared()
  }

  companion object {
    const val CHART_HISTORY_CAPACITY = 60
    const val CHART_THROTTLE_MS = 55L // ~18 FPS (15–20 FPS target)

    fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        SensorsViewModel(SensorsRepository(context.applicationContext))
      }
    }
  }
}

@Composable
fun SensorsScreen(
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val context = LocalContext.current
  val viewModel: SensorsViewModel = viewModel(
    factory = SensorsViewModel.factory(context),
  )
  val state by viewModel.uiState.collectAsStateWithLifecycle(
    minActiveState = Lifecycle.State.RESUMED,
  )
  val expandedSensorIds by viewModel.expandedSensorIds.collectAsStateWithLifecycle()

  DisposableEffect(viewModel, context) {
    onDispose {
      if (context.findParentActivity()?.isChangingConfigurations != true) {
        viewModel.clearAllCharts()
      }
    }
  }

  SensorsScreenContent(
    state = state,
    expandedSensorIds = expandedSensorIds,
    onToggleSensorExpanded = viewModel::toggleSensorExpanded,
    chartContent = { sensor ->
      LiveTriAxisSensorChartPanel(
        sensorId = sensor.id,
        unit = sensor.unit,
        viewModel = viewModel,
      )
    },
    modifier = modifier,
    onValueCopied = onValueCopied,
  )
}

private tailrec fun Context.findParentActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findParentActivity()
  else -> null
}

@Composable
private fun LiveTriAxisSensorChartPanel(
  sensorId: String,
  unit: String,
  viewModel: SensorsViewModel,
) {
  val chartStateFlow = remember(sensorId, viewModel) {
    viewModel.chartStateFor(sensorId)
  }
  val chartState by chartStateFlow.collectAsStateWithLifecycle(
    minActiveState = Lifecycle.State.RESUMED,
  )

  DisposableEffect(sensorId, viewModel) {
    onDispose {
      viewModel.releaseSessionIfCollapsed(sensorId)
    }
  }

  TriAxisSensorChartPanelContent(
    sensorId = sensorId,
    unit = unit,
    chartState = chartState,
    onTogglePause = { viewModel.toggleChartPause(sensorId) },
  )
}

@Composable
private fun TriAxisSensorChartPanelContent(
  sensorId: String,
  unit: String,
  chartState: TriAxisChartUiState,
  onTogglePause: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      StatusBadge(
        text = if (chartState.isPaused) {
          stringResource(R.string.sensors_chart_paused_badge)
        } else {
          stringResource(
            R.string.chart_samples_badge,
            chartState.xValues.size,
            SensorsViewModel.CHART_HISTORY_CAPACITY,
          )
        },
        type = if (chartState.isPaused) BadgeType.Neutral else BadgeType.Good,
      )

      FilledTonalButton(
        onClick = onTogglePause,
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("sensor_chart_pause_$sensorId"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
      ) {
        Icon(
          imageVector = if (chartState.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = stringResource(
            if (chartState.isPaused) R.string.sensors_chart_resume else R.string.sensors_chart_pause,
          ),
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }

    MultiAxisLiveChart(
      xValues = chartState.xValues,
      yValues = chartState.yValues,
      zValues = chartState.zValues,
      unit = unit,
      modifier = Modifier.testTag("sensor_multi_axis_chart_$sensorId"),
    )
  }
}

@Composable
private fun SensorsScreenContent(
  state: SensorsState,
  expandedSensorIds: Set<String>,
  onToggleSensorExpanded: (String) -> Unit,
  chartContent: @Composable (SensorItemInfo) -> Unit,
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val waitingLabel = stringResource(R.string.sensors_waiting_value)
  val triggerLabel = stringResource(R.string.sensors_trigger_value)

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 600.dp)
        .testTag("sensors_screen"),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item(key = "sensors_summary") {
        MetricSectionCard(
          title = stringResource(R.string.sensors_summary_card),
          icon = Icons.Rounded.Sensors,
          headerBadge = {
            StatusBadge(
              text = stringResource(R.string.badge_live),
              type = BadgeType.Good,
            )
          },
        ) {
          ReadableInfoRow(
            label = stringResource(R.string.sensors_label_total),
            value = stringResource(R.string.sensors_count_total, state.totalCount),
            description = stringResource(R.string.sensors_desc_lifecycle),
            badge = state.totalCount.toString(),
            badgeType = if (state.totalCount > 0) BadgeType.Good else BadgeType.Neutral,
            onCopied = onValueCopied,
          )
        }
      }

      if (state.groupedSensors.isEmpty()) {
        item(key = "sensors_empty") {
          MetricSectionCard(
            title = stringResource(R.string.sensors_empty_title),
            icon = Icons.Rounded.Sensors,
          ) {
            ReadableInfoRow(
              label = stringResource(R.string.sensors_empty_title),
              value = stringResource(R.string.value_unavailable),
              description = stringResource(R.string.sensors_empty_desc),
              onCopied = onValueCopied,
            )
          }
        }
      } else {
        SensorCategory.entries.forEach { category ->
          val sensors = state.groupedSensors[category].orEmpty()
          if (sensors.isNotEmpty()) {
            item(key = "category_${category.name}") {
              val (categoryTitle, categoryIcon) = when (category) {
                SensorCategory.Motion ->
                  stringResource(R.string.sensors_category_motion) to Icons.Rounded.Speed
                SensorCategory.Position ->
                  stringResource(R.string.sensors_category_position) to Icons.Rounded.Explore
                SensorCategory.Environment ->
                  stringResource(R.string.sensors_category_environment) to Icons.Rounded.WbSunny
              }

              MetricSectionCard(
                title = categoryTitle,
                icon = categoryIcon,
                headerBadge = {
                  StatusBadge(
                    text = sensors.size.toString(),
                    type = BadgeType.Neutral,
                  )
                },
              ) {
                sensors.forEachIndexed { index, sensor ->
                  val displayValue = when {
                    sensor.liveValueFormatted != null -> sensor.liveValueFormatted
                    sensor.isTriggerOnly -> triggerLabel
                    else -> waitingLabel
                  }
                  val hasLiveReading = sensor.liveValueFormatted != null
                  val badgeText = when {
                    sensor.unit.isNotEmpty() -> sensor.unit
                    hasLiveReading -> stringResource(R.string.badge_live)
                    else -> null
                  }

                  if (sensor.supportsTriAxisChart) {
                    val isExpanded = sensor.id in expandedSensorIds
                    ExpandableTriAxisSensorRow(
                      sensor = sensor,
                      displayValue = displayValue,
                      badgeText = badgeText,
                      hasLiveReading = hasLiveReading,
                      isExpanded = isExpanded,
                      onToggleExpanded = { onToggleSensorExpanded(sensor.id) },
                      onValueCopied = onValueCopied,
                      chartContent = { chartContent(sensor) },
                    )
                    if (index < sensors.lastIndex) {
                      HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                      )
                    }
                  } else {
                    ReadableInfoRow(
                      label = sensor.friendlyName,
                      value = displayValue,
                      description = stringResource(
                        R.string.sensors_meta_format,
                        sensor.vendor,
                        sensor.powerFormatted,
                      ),
                      badge = badgeText,
                      badgeType = if (hasLiveReading) BadgeType.Good else BadgeType.Neutral,
                      onCopied = onValueCopied,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ExpandableTriAxisSensorRow(
  sensor: SensorItemInfo,
  displayValue: String,
  badgeText: String?,
  hasLiveReading: Boolean,
  isExpanded: Boolean,
  onToggleExpanded: () -> Unit,
  onValueCopied: ((String) -> Unit)?,
  chartContent: @Composable () -> Unit,
) {
  val context = LocalContext.current
  val copiedTemplate = stringResource(R.string.copied_to_clipboard, displayValue)

  Column(modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 64.dp)
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onToggleExpanded)
        .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)
        .testTag("sensor_expandable_${sensor.id}"),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.ShowChart,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = sensor.friendlyName,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )

        if (badgeText != null) {
          StatusBadge(
            text = badgeText,
            type = if (hasLiveReading) BadgeType.Good else BadgeType.Neutral,
          )
        }

        Icon(
          imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
          contentDescription = stringResource(R.string.cd_toggle_sensor_chart),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(20.dp),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = displayValue,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(
              R.string.sensors_meta_format,
              sensor.vendor,
              sensor.powerFormatted,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (!isExpanded) {
            Text(
              text = stringResource(R.string.sensors_chart_expand_hint),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }

        IconButton(
          onClick = {
            val clipboard = context.getSystemService(ClipboardManager::class.java)
            clipboard?.setPrimaryClip(ClipData.newPlainText(sensor.friendlyName, displayValue))
            if (onValueCopied != null) {
              onValueCopied(displayValue)
            } else if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
              Toast.makeText(context, copiedTemplate, Toast.LENGTH_SHORT).show()
            }
          },
          modifier = Modifier
            .size(48.dp)
            .testTag("sensor_copy_${sensor.id}"),
        ) {
          Icon(
            imageVector = Icons.Rounded.ContentCopy,
            contentDescription = stringResource(R.string.cd_copy_value),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }

    AnimatedVisibility(
      visible = isExpanded,
      enter = expandVertically(),
      exit = shrinkVertically(),
    ) {
      chartContent()
    }
  }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun SensorsScreenPreview() {
  GearSenseTheme(dynamicColor = false) {
    SensorsScreenContent(
      state = SensorsState(
        totalCount = 4,
        groupedSensors = linkedMapOf(
          SensorCategory.Motion to listOf(
            SensorItemInfo(
              id = "1",
              friendlyName = "Akcelerometr",
              rawName = "BMI260 Accelerometer",
              vendor = "Bosch",
              powerFormatted = "0,18 mA",
              category = SensorCategory.Motion,
              unit = "m/s²",
              isTriggerOnly = false,
              liveValueFormatted = "X: 0,12 · Y: 9,81 · Z: 0,04 m/s²",
              supportsTriAxisChart = true,
            ),
          ),
          SensorCategory.Position to listOf(
            SensorItemInfo(
              id = "2",
              friendlyName = "Magnetometr (kompas)",
              rawName = "AK09918 Magnetometer",
              vendor = "AKM",
              powerFormatted = "1,10 mA",
              category = SensorCategory.Position,
              unit = "µT",
              isTriggerOnly = false,
              liveValueFormatted = "X: -14,20 · Y: 22,50 · Z: -41,80 µT",
              supportsTriAxisChart = true,
            ),
          ),
          SensorCategory.Environment to listOf(
            SensorItemInfo(
              id = "3",
              friendlyName = "Czujnik światła",
              rawName = "TMD3719 Ambient Light",
              vendor = "ams",
              powerFormatted = "0,12 mA",
              category = SensorCategory.Environment,
              unit = "lx",
              isTriggerOnly = false,
              liveValueFormatted = "312,0 lx",
            ),
            SensorItemInfo(
              id = "4",
              friendlyName = "Barometr (ciśnienie)",
              rawName = "ICP20100 Pressure",
              vendor = "TDK-InvenSense",
              powerFormatted = "0,05 mA",
              category = SensorCategory.Environment,
              unit = "hPa",
              isTriggerOnly = false,
              liveValueFormatted = "1013,2 hPa",
            ),
          ),
        ),
      ),
      expandedSensorIds = setOf("1"),
      onToggleSensorExpanded = {},
      chartContent = { sensor ->
        TriAxisSensorChartPanelContent(
          sensorId = sensor.id,
          unit = sensor.unit,
          chartState = TriAxisChartUiState(
            xValues = listOf(0.10f, 0.25f, -0.14f, 0.18f, 0.05f, 0.12f),
            yValues = listOf(9.78f, 9.83f, 9.74f, 9.86f, 9.80f, 9.81f),
            zValues = listOf(-0.20f, 0.08f, -0.05f, 0.12f, -0.02f, 0.04f),
            isPaused = false,
          ),
          onTogglePause = {},
        )
      },
    )
  }
}
