package com.gearsense.app.ui.screens

import android.content.res.Configuration
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.gearsense.app.data.AppSettings
import com.gearsense.app.data.RefreshInterval
import com.gearsense.app.data.SettingsRepository
import com.gearsense.app.data.TemperatureUnit
import com.gearsense.app.data.ThemeMode
import com.gearsense.app.ui.components.BadgeType
import com.gearsense.app.ui.components.MetricSectionCard
import com.gearsense.app.ui.components.StatusBadge
import com.gearsense.app.ui.theme.GearSenseTheme

@Composable
fun SettingsScreen(
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val repository = remember(context) { SettingsRepository.getInstance(context) }
  val settings by repository.settings.collectAsStateWithLifecycle()
  val isDynamicColorSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

  SettingsScreenContent(
    settings = settings,
    isDynamicColorSupported = isDynamicColorSupported,
    onSelectThemeMode = repository::setThemeMode,
    onToggleDynamicColor = repository::setDynamicColor,
    onSelectTemperatureUnit = repository::setTemperatureUnit,
    onSelectRefreshInterval = repository::setRefreshInterval,
    modifier = modifier,
  )
}

@Composable
private fun SettingsScreenContent(
  settings: AppSettings,
  isDynamicColorSupported: Boolean,
  onSelectThemeMode: (ThemeMode) -> Unit,
  onToggleDynamicColor: (Boolean) -> Unit,
  onSelectTemperatureUnit: (TemperatureUnit) -> Unit,
  onSelectRefreshInterval: (RefreshInterval) -> Unit,
  modifier: Modifier = Modifier,
) {
  val activeThemeLabel = when (settings.themeMode) {
    ThemeMode.System -> stringResource(R.string.settings_theme_system)
    ThemeMode.Light -> stringResource(R.string.settings_theme_light)
    ThemeMode.Dark -> stringResource(R.string.settings_theme_dark)
    ThemeMode.Amoled -> stringResource(R.string.settings_theme_amoled)
  }

  val activeIntervalLabel = when (settings.refreshInterval) {
    RefreshInterval.OneSecond -> stringResource(R.string.settings_interval_1s)
    RefreshInterval.TwoSeconds -> stringResource(R.string.settings_interval_2s)
    RefreshInterval.FiveSeconds -> stringResource(R.string.settings_interval_5s)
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
        .testTag("settings_screen"),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      MetricSectionCard(
        title = stringResource(R.string.settings_card_appearance),
        icon = Icons.Rounded.Palette,
        headerBadge = {
          StatusBadge(
            text = activeThemeLabel,
            type = BadgeType.Neutral,
          )
        },
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = stringResource(R.string.settings_label_theme),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(R.string.settings_desc_theme),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            SettingsOptionChip(
              label = stringResource(R.string.settings_theme_system),
              selected = settings.themeMode == ThemeMode.System,
              onClick = { onSelectThemeMode(ThemeMode.System) },
              modifier = Modifier
                .weight(1f)
                .testTag("settings_theme_system"),
            )
            SettingsOptionChip(
              label = stringResource(R.string.settings_theme_light),
              selected = settings.themeMode == ThemeMode.Light,
              onClick = { onSelectThemeMode(ThemeMode.Light) },
              modifier = Modifier
                .weight(1f)
                .testTag("settings_theme_light"),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            SettingsOptionChip(
              label = stringResource(R.string.settings_theme_dark),
              selected = settings.themeMode == ThemeMode.Dark,
              onClick = { onSelectThemeMode(ThemeMode.Dark) },
              modifier = Modifier
                .weight(1f)
                .testTag("settings_theme_dark"),
            )
            SettingsOptionChip(
              label = stringResource(R.string.settings_theme_amoled),
              selected = settings.themeMode == ThemeMode.Amoled,
              onClick = { onSelectThemeMode(ThemeMode.Amoled) },
              modifier = Modifier
                .weight(1f)
                .testTag("settings_theme_amoled"),
            )
          }
        }

        HorizontalDivider(
          modifier = Modifier.padding(horizontal = 16.dp),
          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        )

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = stringResource(R.string.settings_label_dynamic_color),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = stringResource(
                if (isDynamicColorSupported) {
                  R.string.settings_desc_dynamic_color
                } else {
                  R.string.settings_desc_dynamic_color_unsupported
                },
              ),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          Switch(
            checked = isDynamicColorSupported && settings.dynamicColor,
            onCheckedChange = onToggleDynamicColor,
            enabled = isDynamicColorSupported,
            modifier = Modifier.testTag("settings_dynamic_color_switch"),
          )
        }
      }

      MetricSectionCard(
        title = stringResource(R.string.settings_card_units),
        icon = Icons.Rounded.Thermostat,
        headerBadge = {
          StatusBadge(
            text = settings.temperatureUnit.symbol,
            type = BadgeType.Good,
          )
        },
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = stringResource(R.string.settings_label_temp_unit),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(R.string.settings_desc_temp_unit),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            SettingsOptionChip(
              label = stringResource(R.string.settings_temp_celsius),
              selected = settings.temperatureUnit == TemperatureUnit.Celsius,
              onClick = { onSelectTemperatureUnit(TemperatureUnit.Celsius) },
              modifier = Modifier
                .weight(1f)
                .testTag("settings_temp_celsius"),
            )
            SettingsOptionChip(
              label = stringResource(R.string.settings_temp_fahrenheit),
              selected = settings.temperatureUnit == TemperatureUnit.Fahrenheit,
              onClick = { onSelectTemperatureUnit(TemperatureUnit.Fahrenheit) },
              modifier = Modifier
                .weight(1f)
                .testTag("settings_temp_fahrenheit"),
            )
          }
        }
      }

      MetricSectionCard(
        title = stringResource(R.string.settings_card_refresh),
        icon = Icons.Rounded.Speed,
        headerBadge = {
          StatusBadge(
            text = activeIntervalLabel,
            type = BadgeType.Good,
          )
        },
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = stringResource(R.string.settings_label_refresh),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(R.string.settings_desc_refresh),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            SettingsOptionChip(
              label = stringResource(R.string.settings_interval_1s),
              selected = settings.refreshInterval == RefreshInterval.OneSecond,
              onClick = { onSelectRefreshInterval(RefreshInterval.OneSecond) },
              modifier = Modifier
                .weight(1f)
                .testTag("settings_interval_1s"),
            )
            SettingsOptionChip(
              label = stringResource(R.string.settings_interval_2s),
              selected = settings.refreshInterval == RefreshInterval.TwoSeconds,
              onClick = { onSelectRefreshInterval(RefreshInterval.TwoSeconds) },
              modifier = Modifier
                .weight(1f)
                .testTag("settings_interval_2s"),
            )
            SettingsOptionChip(
              label = stringResource(R.string.settings_interval_5s),
              selected = settings.refreshInterval == RefreshInterval.FiveSeconds,
              onClick = { onSelectRefreshInterval(RefreshInterval.FiveSeconds) },
              modifier = Modifier
                .weight(1f)
                .testTag("settings_interval_5s"),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SettingsOptionChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  FilterChip(
    selected = selected,
    onClick = onClick,
    modifier = modifier.heightIn(min = 48.dp),
    label = {
      Text(
        text = label,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    },
    leadingIcon = if (selected) {
      {
        Icon(
          imageVector = Icons.Rounded.Check,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
      }
    } else {
      null
    },
  )
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "AMOLED", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun SettingsScreenPreview() {
  GearSenseTheme(themeMode = ThemeMode.Amoled, dynamicColor = false) {
    SettingsScreenContent(
      settings = AppSettings(
        themeMode = ThemeMode.Amoled,
        dynamicColor = true,
        temperatureUnit = TemperatureUnit.Celsius,
        refreshInterval = RefreshInterval.TwoSeconds,
      ),
      isDynamicColorSupported = true,
      onSelectThemeMode = {},
      onToggleDynamicColor = {},
      onSelectTemperatureUnit = {},
      onSelectRefreshInterval = {},
    )
  }
}
