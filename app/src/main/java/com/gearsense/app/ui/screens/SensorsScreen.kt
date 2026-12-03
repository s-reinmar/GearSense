package com.gearsense.app.ui.screens

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import com.gearsense.app.ui.components.BadgeType
import com.gearsense.app.ui.components.MetricSectionCard
import com.gearsense.app.ui.components.ReadableInfoRow
import com.gearsense.app.ui.components.StatusBadge
import com.gearsense.app.ui.theme.GearSenseTheme
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class SensorsViewModel(
  repository: SensorsRepository,
) : ViewModel() {
  // stopTimeoutMillis = 0L guarantees immediate sensor listener unregistration on leaving RESUMED.
  val uiState: StateFlow<SensorsState> = repository
    .observeSensors(uiUpdateIntervalMs = 350L)
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 0L),
      initialValue = repository.readStaticSnapshot(),
    )

  companion object {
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

  SensorsScreenContent(
    state = state,
    modifier = modifier,
    onValueCopied = onValueCopied,
  )
}

@Composable
private fun SensorsScreenContent(
  state: SensorsState,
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
                sensors.forEach { sensor ->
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
    )
  }
}
