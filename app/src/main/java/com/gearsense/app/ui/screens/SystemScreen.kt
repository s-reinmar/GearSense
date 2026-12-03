package com.gearsense.app.ui.screens

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.gearsense.app.data.DeviceIdentity
import com.gearsense.app.data.RamInfo
import com.gearsense.app.data.RamStatus
import com.gearsense.app.data.SystemInfo
import com.gearsense.app.data.SystemRepository
import com.gearsense.app.ui.components.BadgeType
import com.gearsense.app.ui.components.DonutProgressChart
import com.gearsense.app.ui.components.MetricSectionCard
import com.gearsense.app.ui.components.ReadableInfoRow
import com.gearsense.app.ui.components.StatusBadge
import com.gearsense.app.ui.theme.GearSenseTheme
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class SystemViewModel(
  repository: SystemRepository,
) : ViewModel() {
  val uiState: StateFlow<SystemInfo> = repository
    .observeSystemInfo(intervalMs = 2_000L)
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000L),
      initialValue = repository.readSnapshot(),
    )

  companion object {
    fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        SystemViewModel(SystemRepository(context.applicationContext))
      }
    }
  }
}

@Composable
fun SystemScreen(
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val context = LocalContext.current
  val viewModel: SystemViewModel = viewModel(
    factory = SystemViewModel.factory(context),
  )
  val systemInfo by viewModel.uiState.collectAsStateWithLifecycle()

  SystemScreenContent(
    systemInfo = systemInfo,
    modifier = modifier,
    onValueCopied = onValueCopied,
  )
}

@Composable
private fun SystemScreenContent(
  systemInfo: SystemInfo,
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val (ramBadgeText, ramBadgeType) = when (systemInfo.ram.status) {
    RamStatus.Optimal -> stringResource(R.string.system_ram_status_optimal) to BadgeType.Good
    RamStatus.High -> stringResource(R.string.system_ram_status_high) to BadgeType.Neutral
    RamStatus.LowMemory -> stringResource(R.string.system_ram_status_low) to BadgeType.Warning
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
        .testTag("system_screen"),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      MetricSectionCard(
        title = stringResource(R.string.system_card_device),
        icon = Icons.Rounded.PhoneAndroid,
      ) {
        ReadableInfoRow(
          label = stringResource(R.string.system_label_model),
          value = systemInfo.device.model,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.system_label_manufacturer),
          value = systemInfo.device.manufacturer,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.system_label_codename),
          value = systemInfo.device.codename,
          description = stringResource(R.string.system_desc_codename),
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.system_label_board),
          value = systemInfo.device.board,
          description = stringResource(R.string.system_desc_board),
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.system_label_hardware),
          value = systemInfo.device.hardware,
          onCopied = onValueCopied,
        )
      }

      MetricSectionCard(
        title = stringResource(R.string.system_card_ram),
        icon = Icons.Rounded.Memory,
        headerBadge = {
          StatusBadge(
            text = ramBadgeText,
            type = ramBadgeType,
          )
        },
      ) {
        val ramDonutColor = when (ramBadgeType) {
          BadgeType.Good -> MaterialTheme.colorScheme.tertiary
          BadgeType.Warning -> MaterialTheme.colorScheme.error
          BadgeType.Neutral -> MaterialTheme.colorScheme.primary
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          DonutProgressChart(
            progress = systemInfo.ram.usageFraction,
            centerText = "${systemInfo.ram.usagePercent}%",
            subText = stringResource(R.string.system_donut_ram_subtext),
            color = ramDonutColor,
            size = 126.dp,
            strokeWidth = 12.dp,
          )

          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = stringResource(R.string.system_ram_usage_label),
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = stringResource(
                R.string.system_ram_used_of_total,
                systemInfo.ram.usedFormatted,
                systemInfo.ram.totalFormatted,
                systemInfo.ram.usagePercent,
              ),
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = stringResource(
                R.string.system_ram_available_short,
                systemInfo.ram.availableFormatted,
              ),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        ReadableInfoRow(
          label = stringResource(R.string.system_label_ram_total),
          value = systemInfo.ram.totalFormatted,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.system_label_ram_used),
          value = "${systemInfo.ram.usedFormatted} (${systemInfo.ram.usagePercent}%)",
          badge = ramBadgeText,
          badgeType = ramBadgeType,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.system_label_ram_available),
          value = systemInfo.ram.availableFormatted,
          description = stringResource(R.string.system_desc_ram_available),
          onCopied = onValueCopied,
        )
      }

      MetricSectionCard(
        title = stringResource(R.string.system_card_uptime),
        icon = Icons.Rounded.Schedule,
        headerBadge = {
          StatusBadge(
            text = stringResource(R.string.system_badge_active),
            type = BadgeType.Good,
          )
        },
      ) {
        ReadableInfoRow(
          label = stringResource(R.string.system_label_uptime),
          value = systemInfo.uptimeFormatted,
          description = stringResource(R.string.system_desc_uptime),
          onCopied = onValueCopied,
        )
      }
    }
  }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun SystemScreenPreview() {
  GearSenseTheme(dynamicColor = false) {
    SystemScreenContent(
      systemInfo = SystemInfo(
        device = DeviceIdentity(
          model = "Pixel 9 Pro",
          manufacturer = "Google",
          codename = "caiman",
          board = "caiman",
          hardware = "caiman",
        ),
        ram = RamInfo(
          totalBytes = 12L * 1024 * 1024 * 1024,
          availableBytes = 5L * 1024 * 1024 * 1024,
          usedBytes = 7L * 1024 * 1024 * 1024,
          usageFraction = 0.58f,
          usagePercent = 58,
          totalFormatted = "12,00 GB",
          usedFormatted = "7,00 GB",
          availableFormatted = "5,00 GB",
          status = RamStatus.Optimal,
        ),
        uptimeFormatted = "2 dni, 4 godz. 15 min",
      ),
    )
  }
}
