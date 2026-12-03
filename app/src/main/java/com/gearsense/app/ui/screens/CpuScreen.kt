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
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.gearsense.app.data.CpuCoreSnapshot
import com.gearsense.app.data.CpuInfo
import com.gearsense.app.data.CpuRepository
import com.gearsense.app.data.RefreshInterval
import com.gearsense.app.data.SettingsRepository
import com.gearsense.app.ui.components.BadgeType
import com.gearsense.app.ui.components.LiveLineChart
import com.gearsense.app.ui.components.LiveMetricTileGrid
import com.gearsense.app.ui.components.LiveMetricTileItem
import com.gearsense.app.ui.components.MetricSectionCard
import com.gearsense.app.ui.components.ReadableInfoRow
import com.gearsense.app.ui.components.StatusBadge
import com.gearsense.app.ui.theme.GearSenseTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class CpuUiState(
  val cpuInfo: CpuInfo? = null,
  val avgFreqHistoryMhz: List<Float> = emptyList(),
  val refreshInterval: RefreshInterval = RefreshInterval.TwoSeconds,
)

class CpuViewModel(
  repository: CpuRepository,
  settingsRepository: SettingsRepository,
) : ViewModel() {
  private val bufferLock = Any()
  private val avgFreqHistoryBuffer = ArrayDeque<Float>(HISTORY_CAPACITY)

  @OptIn(ExperimentalCoroutinesApi::class)
  val uiState: StateFlow<CpuUiState> = settingsRepository.settings
    .map { it.refreshInterval }
    .distinctUntilChanged()
    .flatMapLatest { interval ->
      repository.observeCpuInfo(intervalMs = interval.intervalMs).map { info ->
        val historySnapshot = appendAverageFreqSample(info)
        CpuUiState(
          cpuInfo = info,
          avgFreqHistoryMhz = historySnapshot,
          refreshInterval = interval,
        )
      }
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 0L),
      initialValue = CpuUiState(
        refreshInterval = settingsRepository.settings.value.refreshInterval,
      ),
    )

  private fun appendAverageFreqSample(info: CpuInfo): List<Float> = synchronized(bufferLock) {
    val activeFreqsKHz = info.cores.mapNotNull { core ->
      if (core.isOnline) core.currentFreqKHz else null
    }
    if (activeFreqsKHz.isNotEmpty()) {
      val avgMhz = (activeFreqsKHz.sum().toDouble() / activeFreqsKHz.size.toDouble() / 1_000.0).toFloat()
      if (avgFreqHistoryBuffer.size >= HISTORY_CAPACITY) {
        avgFreqHistoryBuffer.removeFirst()
      }
      avgFreqHistoryBuffer.addLast(avgMhz)
    }
    avgFreqHistoryBuffer.toList()
  }

  fun clearHistory() {
    synchronized(bufferLock) {
      avgFreqHistoryBuffer.clear()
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
        CpuViewModel(
          repository = CpuRepository(),
          settingsRepository = SettingsRepository.getInstance(context.applicationContext),
        )
      }
    }
  }
}

@Composable
fun CpuScreen(
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val context = LocalContext.current
  val viewModel: CpuViewModel = viewModel(factory = CpuViewModel.factory(context))
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  DisposableEffect(viewModel, context) {
    onDispose {
      if (context.findHostActivity()?.isChangingConfigurations != true) {
        viewModel.clearHistory()
      }
    }
  }

  val current = uiState.cpuInfo
  if (current == null) {
    Box(
      modifier = modifier.fillMaxSize(),
      contentAlignment = Alignment.Center,
    ) {
      CircularProgressIndicator()
    }
  } else {
    CpuScreenContent(
      cpuInfo = current,
      avgFreqHistoryMhz = uiState.avgFreqHistoryMhz,
      refreshInterval = uiState.refreshInterval,
      modifier = modifier,
      onValueCopied = onValueCopied,
    )
  }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findHostActivity()
  else -> null
}

@Composable
private fun CpuScreenContent(
  cpuInfo: CpuInfo,
  avgFreqHistoryMhz: List<Float>,
  refreshInterval: RefreshInterval = RefreshInterval.TwoSeconds,
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val abiDescription = when {
    cpuInfo.has64BitSupport && cpuInfo.has32BitSupport ->
      stringResource(R.string.cpu_desc_abis_both)
    cpuInfo.has64BitSupport ->
      stringResource(R.string.cpu_desc_abis_64_only)
    else ->
      stringResource(R.string.cpu_desc_abis_32_only)
  }

  val archBadgeText = if (cpuInfo.has64BitSupport) {
    stringResource(R.string.cpu_badge_64bit)
  } else {
    stringResource(R.string.cpu_badge_32bit)
  }
  val archBadgeType = if (cpuInfo.has64BitSupport) BadgeType.Good else BadgeType.Neutral

  val coreOfflineLabel = stringResource(R.string.cpu_core_offline)
  val coreBlockedLabel = stringResource(R.string.cpu_core_blocked)
  val coreBlockedSubtitle = stringResource(R.string.cpu_core_blocked_sub)

  val coreTiles = cpuInfo.cores.map { core ->
    val title = stringResource(R.string.cpu_core_title, core.index)
    val value = when {
      !core.isOnline -> coreOfflineLabel
      core.currentFreqFormatted != null -> core.currentFreqFormatted
      else -> coreBlockedLabel
    }
    val subtitle = when {
      !core.isOnline -> null
      core.minFreqFormatted != null && core.maxFreqFormatted != null ->
        stringResource(R.string.cpu_core_range, core.minFreqFormatted, core.maxFreqFormatted)
      core.currentFreqFormatted == null -> coreBlockedSubtitle
      else -> null
    }
    val status = when {
      !core.isOnline -> BadgeType.Neutral
      core.relativeLoad != null && core.relativeLoad >= 0.85f -> BadgeType.Warning
      core.currentFreqFormatted != null -> BadgeType.Good
      else -> BadgeType.Neutral
    }

    LiveMetricTileItem(
      id = "cpu_${core.index}",
      title = title,
      value = value,
      subtitle = subtitle,
      progress = core.relativeLoad,
      status = status,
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
        .testTag("cpu_screen"),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      MetricSectionCard(
        title = stringResource(R.string.cpu_card_overview),
        icon = Icons.Rounded.Memory,
        headerBadge = {
          StatusBadge(
            text = archBadgeText,
            type = archBadgeType,
          )
        },
      ) {
        ReadableInfoRow(
          label = stringResource(R.string.cpu_label_architecture),
          value = cpuInfo.architectureLabel,
          description = stringResource(R.string.cpu_desc_architecture),
          badge = archBadgeText,
          badgeType = archBadgeType,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.cpu_label_abis),
          value = cpuInfo.supportedAbis.joinToString(", ").ifBlank {
            stringResource(R.string.value_unknown)
          },
          description = abiDescription,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.cpu_label_cores),
          value = stringResource(
            R.string.cpu_cores_value,
            cpuInfo.physicalCoreCount,
            cpuInfo.coreTopologyLabel,
          ),
          description = stringResource(R.string.cpu_desc_cores),
          onCopied = onValueCopied,
        )
      }

      MetricSectionCard(
        title = stringResource(R.string.cpu_card_live_freq),
        icon = Icons.Rounded.Speed,
        headerBadge = {
          StatusBadge(
            text = stringResource(R.string.cpu_live_badge_interval, refreshInterval.seconds),
            type = if (cpuInfo.isSysfsFreqReadable) BadgeType.Good else BadgeType.Neutral,
          )
        },
      ) {
        Text(
          text = stringResource(R.string.cpu_chart_avg_title_samples, refreshInterval.seconds),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
        )
        LiveLineChart(
          values = avgFreqHistoryMhz,
          lineColor = MaterialTheme.colorScheme.primary,
          unit = "MHz",
          minLabel = true,
          modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("cpu_avg_freq_chart"),
        )

        LiveMetricTileGrid(
          items = coreTiles,
          onTileCopied = onValueCopied,
        )

        if (!cpuInfo.isSysfsFreqReadable) {
          ReadableInfoRow(
            label = stringResource(R.string.cpu_sysfs_restricted_label),
            value = stringResource(R.string.cpu_sysfs_restricted_value),
            description = stringResource(R.string.cpu_sysfs_restricted_desc),
            badge = stringResource(R.string.cpu_sysfs_restricted_badge),
            badgeType = BadgeType.Neutral,
            onCopied = onValueCopied,
          )
        }
      }

      MetricSectionCard(
        title = stringResource(R.string.cpu_card_procinfo),
        icon = Icons.Rounded.DeveloperBoard,
        headerBadge = {
          StatusBadge(
            text = if (cpuInfo.isProcCpuInfoReadable) {
              stringResource(R.string.cpu_proc_access_ok)
            } else {
              stringResource(R.string.cpu_sysfs_restricted_badge)
            },
            type = if (cpuInfo.isProcCpuInfoReadable) BadgeType.Good else BadgeType.Neutral,
          )
        },
      ) {
        ReadableInfoRow(
          label = stringResource(R.string.cpu_label_soc),
          value = cpuInfo.socName,
          onCopied = onValueCopied,
        )

        if (!cpuInfo.implementerName.isNullOrBlank()) {
          ReadableInfoRow(
            label = stringResource(R.string.cpu_label_implementer),
            value = cpuInfo.implementerName,
            onCopied = onValueCopied,
          )
        }

        if (!cpuInfo.highlightedFeatures.isNullOrBlank()) {
          ReadableInfoRow(
            label = stringResource(R.string.cpu_label_features),
            value = cpuInfo.highlightedFeatures,
            onCopied = onValueCopied,
          )
        }

        if (!cpuInfo.isProcCpuInfoReadable) {
          ReadableInfoRow(
            label = stringResource(R.string.cpu_label_proc_access),
            value = stringResource(R.string.cpu_proc_access_restricted),
            description = stringResource(R.string.cpu_proc_access_restricted_desc),
            badge = stringResource(R.string.cpu_sysfs_restricted_badge),
            badgeType = BadgeType.Neutral,
            onCopied = onValueCopied,
          )
        }
      }
    }
  }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun CpuScreenPreview() {
  GearSenseTheme(dynamicColor = false) {
    CpuScreenContent(
      cpuInfo = CpuInfo(
        architectureLabel = "ARM 64-bit (arm64-v8a)",
        supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
        has64BitSupport = true,
        has32BitSupport = true,
        physicalCoreCount = 8,
        coreTopologyLabel = "8-rdzeniowy · układ 1+3+4",
        socName = "Google Tensor G4",
        implementerName = "ARM (0x41)",
        highlightedFeatures = "NEON / ASIMD, AES, SHA-256, CRC32, FP16 (28 łącznie)",
        isProcCpuInfoReadable = true,
        isSysfsFreqReadable = true,
        cores = listOf(
          CpuCoreSnapshot(0, true, 1_190_000L, 300_000L, 1_950_000L, "1,19 GHz", "300 MHz", "1,95 GHz", 0.61f),
          CpuCoreSnapshot(1, true, 960_000L, 300_000L, 1_950_000L, "960 MHz", "300 MHz", "1,95 GHz", 0.49f),
          CpuCoreSnapshot(2, true, 1_820_000L, 400_000L, 2_600_000L, "1,82 GHz", "400 MHz", "2,60 GHz", 0.70f),
          CpuCoreSnapshot(3, true, 2_910_000L, 500_000L, 3_100_000L, "2,91 GHz", "500 MHz", "3,10 GHz", 0.94f),
        ),
      ),
      avgFreqHistoryMhz = listOf(1240f, 1480f, 1390f, 1650f, 1890f, 1740f, 1980f, 1720f),
    )
  }
}
