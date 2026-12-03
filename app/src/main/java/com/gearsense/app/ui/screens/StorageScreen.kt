package com.gearsense.app.ui.screens

import android.content.Context
import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.gearsense.app.data.StorageInfo
import com.gearsense.app.data.StoragePartitionInfo
import com.gearsense.app.data.StorageRepository
import com.gearsense.app.data.StorageUsageStatus
import com.gearsense.app.data.SystemPathEntry
import com.gearsense.app.ui.components.BadgeType
import com.gearsense.app.ui.components.DonutProgressChart
import com.gearsense.app.ui.components.MetricProgressRow
import com.gearsense.app.ui.components.MetricSectionCard
import com.gearsense.app.ui.components.ReadableInfoRow
import com.gearsense.app.ui.components.StatusBadge
import com.gearsense.app.ui.theme.GearSenseTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class StorageViewModel(
  private val repository: StorageRepository,
) : ViewModel() {
  private val _uiState = MutableStateFlow<StorageInfo?>(null)
  val uiState: StateFlow<StorageInfo?> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      _uiState.value = withContext(Dispatchers.IO) {
        repository.readStorageInfo()
      }
    }
  }

  companion object {
    fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        StorageViewModel(StorageRepository(context.applicationContext))
      }
    }
  }
}

@Composable
fun StorageScreen(
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val context = LocalContext.current
  val viewModel: StorageViewModel = viewModel(
    factory = StorageViewModel.factory(context),
  )
  val storageInfo by viewModel.uiState.collectAsStateWithLifecycle()

  val current = storageInfo
  if (current == null) {
    Box(
      modifier = modifier.fillMaxSize(),
      contentAlignment = Alignment.Center,
    ) {
      CircularProgressIndicator()
    }
  } else {
    StorageScreenContent(
      info = current,
      modifier = modifier,
      onValueCopied = onValueCopied,
    )
  }
}

@Composable
private fun StorageScreenContent(
  info: StorageInfo,
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  var pathsExpanded by rememberSaveable { mutableStateOf(false) }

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
        .testTag("storage_screen"),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      StoragePartitionCard(
        title = stringResource(R.string.storage_card_internal),
        icon = Icons.Rounded.PhoneAndroid,
        partition = info.internalStorage,
        useDonutChart = true,
        onValueCopied = onValueCopied,
      )

      info.sdCardStorage?.let { sdCard ->
        StoragePartitionCard(
          title = stringResource(R.string.storage_card_sd),
          icon = Icons.Rounded.SdStorage,
          partition = sdCard,
          onValueCopied = onValueCopied,
        )
      }

      StoragePartitionCard(
        title = stringResource(R.string.storage_card_system),
        icon = Icons.Rounded.Storage,
        partition = info.systemPartition,
        onValueCopied = onValueCopied,
      )

      ExpandableSystemPathsCard(
        paths = info.systemPaths,
        expanded = pathsExpanded,
        onToggle = { pathsExpanded = !pathsExpanded },
        onValueCopied = onValueCopied,
      )
    }
  }
}

@Composable
private fun StoragePartitionCard(
  title: String,
  icon: ImageVector,
  partition: StoragePartitionInfo,
  useDonutChart: Boolean = false,
  onValueCopied: ((String) -> Unit)?,
) {
  val (statusText, statusBadgeType) = when (partition.status) {
    StorageUsageStatus.Optimal -> stringResource(R.string.storage_status_optimal) to BadgeType.Good
    StorageUsageStatus.High -> stringResource(R.string.storage_status_high) to BadgeType.Neutral
    StorageUsageStatus.LowSpace -> stringResource(R.string.storage_status_low) to BadgeType.Warning
  }

  MetricSectionCard(
    title = title,
    icon = icon,
    headerBadge = {
      StatusBadge(
        text = if (partition.isAccessible) "${partition.usagePercent}%" else stringResource(R.string.cpu_sysfs_restricted_badge),
        type = if (partition.isAccessible) statusBadgeType else BadgeType.Neutral,
      )
    },
  ) {
    if (!partition.isAccessible) {
      ReadableInfoRow(
        label = title,
        value = stringResource(R.string.value_restricted_by_android),
        description = partition.path,
        badgeType = BadgeType.Neutral,
        onCopied = onValueCopied,
      )
    } else {
      if (useDonutChart) {
        val donutColor = when (statusBadgeType) {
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
            progress = partition.usageFraction,
            centerText = "${partition.usagePercent}%",
            subText = stringResource(R.string.storage_donut_subtext),
            color = donutColor,
            size = 126.dp,
            strokeWidth = 12.dp,
          )

          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = stringResource(R.string.storage_progress_label),
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = stringResource(
                R.string.storage_used_of_total,
                partition.usedFormatted,
                partition.totalFormatted,
                partition.usagePercent,
              ),
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = stringResource(R.string.storage_free_short, partition.freeFormatted),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        MetricProgressRow(
          label = stringResource(R.string.storage_progress_label),
          progress = partition.usageFraction,
          primaryText = stringResource(
            R.string.storage_used_of_total,
            partition.usedFormatted,
            partition.totalFormatted,
            partition.usagePercent,
          ),
          secondaryText = stringResource(R.string.storage_free_short, partition.freeFormatted),
          badge = statusText,
          badgeType = statusBadgeType,
        )
      }
      ReadableInfoRow(
        label = stringResource(R.string.storage_label_total),
        value = partition.totalFormatted,
        onCopied = onValueCopied,
      )
      ReadableInfoRow(
        label = stringResource(R.string.storage_label_used),
        value = "${partition.usedFormatted} (${partition.usagePercent}%)",
        onCopied = onValueCopied,
      )
      ReadableInfoRow(
        label = stringResource(R.string.storage_label_free),
        value = partition.freeFormatted,
        badge = statusText,
        badgeType = statusBadgeType,
        onCopied = onValueCopied,
      )
    }
  }
}

@Composable
private fun ExpandableSystemPathsCard(
  paths: List<SystemPathEntry>,
  expanded: Boolean,
  onToggle: () -> Unit,
  onValueCopied: ((String) -> Unit)?,
) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ),
    border = BorderStroke(
      width = 1.dp,
      color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
    ),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 64.dp)
          .clickable(onClick = onToggle)
          .padding(horizontal = 16.dp, vertical = 14.dp)
          .testTag("storage_paths_toggle"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.primaryContainer,
        ) {
          Icon(
            imageVector = Icons.Rounded.Folder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
              .padding(8.dp)
              .size(20.dp),
          )
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = stringResource(R.string.storage_paths_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(R.string.storage_paths_expand_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        StatusBadge(
          text = stringResource(R.string.storage_paths_count, paths.size),
          type = BadgeType.Neutral,
        )

        Icon(
          imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
          contentDescription = stringResource(R.string.cd_toggle_paths),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      AnimatedVisibility(
        visible = expanded,
        enter = expandVertically(),
        exit = shrinkVertically(),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        ) {
          HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
          )
          paths.forEach { entry ->
            ReadableInfoRow(
              label = entry.friendlyName,
              value = entry.path,
              description = entry.description,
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
private fun StorageScreenPreview() {
  GearSenseTheme(dynamicColor = false) {
    StorageScreenContent(
      info = StorageInfo(
        internalStorage = StoragePartitionInfo(
          id = "internal",
          path = "/data",
          isAccessible = true,
          totalBytes = 128L * 1024 * 1024 * 1024,
          freeBytes = 46L * 1024 * 1024 * 1024,
          usedBytes = 82L * 1024 * 1024 * 1024,
          usageFraction = 0.64f,
          usagePercent = 64,
          totalFormatted = "128,00 GB",
          usedFormatted = "82,00 GB",
          freeFormatted = "46,00 GB",
          status = StorageUsageStatus.Optimal,
        ),
        sdCardStorage = null,
        systemPartition = StoragePartitionInfo(
          id = "system",
          path = "/system",
          isAccessible = true,
          totalBytes = 8L * 1024 * 1024 * 1024,
          freeBytes = 1L * 1024 * 1024 * 1024,
          usedBytes = 7L * 1024 * 1024 * 1024,
          usageFraction = 0.87f,
          usagePercent = 87,
          totalFormatted = "8,00 GB",
          usedFormatted = "7,00 GB",
          freeFormatted = "1,00 GB",
          status = StorageUsageStatus.High,
        ),
        systemPaths = listOf(
          SystemPathEntry("Zdjęcia DCIM", "/storage/emulated/0/DCIM", "Domyślny katalog zdjęć."),
          SystemPathEntry("Pobrane", "/storage/emulated/0/Download", "Pliki pobrane."),
        ),
      ),
    )
  }
}
