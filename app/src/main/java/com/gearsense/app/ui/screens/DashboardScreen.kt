package com.gearsense.app.ui.screens

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.gearsense.app.data.BatteryRepository
import com.gearsense.app.data.CpuRepository
import com.gearsense.app.data.DisplayRepository
import com.gearsense.app.data.NetworkRepository
import com.gearsense.app.data.RamStatus
import com.gearsense.app.data.SensorsRepository
import com.gearsense.app.data.StorageRepository
import com.gearsense.app.data.StorageUsageStatus
import com.gearsense.app.data.SystemRepository
import com.gearsense.app.data.SystemThermalLevel
import com.gearsense.app.data.ThermalRepository
import com.gearsense.app.data.WifiConnectionStatus
import com.gearsense.app.ui.components.BadgeType
import com.gearsense.app.ui.components.StatusBadge
import com.gearsense.app.ui.navigation.Screen
import com.gearsense.app.ui.navigation.ScreenSearchResult
import com.gearsense.app.ui.navigation.SearchIndex
import com.gearsense.app.ui.theme.GearSenseTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive

data class TileLiveSummary(
  val text: String,
  val badgeType: BadgeType = BadgeType.Neutral,
)

class DashboardViewModel(
  private val context: Context,
) : ViewModel() {
  private val systemRepo = SystemRepository(context)
  private val batteryRepo = BatteryRepository(context)
  private val thermalRepo = ThermalRepository(context)
  private val networkRepo = NetworkRepository(context)
  private val displayRepo = DisplayRepository(context)
  private val storageRepo = StorageRepository(context)
  private val cpuRepo = CpuRepository()
  private val sensorsRepo = SensorsRepository(context)

  private val staticSummariesFlow: Flow<Map<Screen, TileLiveSummary>> = flow {
    val map = mutableMapOf<Screen, TileLiveSummary>()

    runCatching {
      val cpu = cpuRepo.readSnapshot()
      map[Screen.PROCESSOR] = TileLiveSummary("${cpu.physicalCoreCount} rdzeni", BadgeType.Neutral)
    }

    runCatching {
      val display = displayRepo.readDisplayInfo()
      val badgeType = if (display.currentRefreshRateHz >= 89.5f) BadgeType.Good else BadgeType.Neutral
      map[Screen.DISPLAY] = TileLiveSummary(display.currentRefreshRateFormatted, badgeType)
    }

    map[Screen.ANDROID] = TileLiveSummary("Android ${Build.VERSION.RELEASE}", BadgeType.Good)

    runCatching {
      val sensors = sensorsRepo.readStaticSnapshot()
      map[Screen.SENSORS] = TileLiveSummary("${sensors.totalCount} szt.", BadgeType.Neutral)
    }

    runCatching {
      val storage = storageRepo.readStorageInfo().internalStorage
      if (storage.isAccessible) {
        val type = when (storage.status) {
          StorageUsageStatus.Optimal -> BadgeType.Good
          StorageUsageStatus.High -> BadgeType.Neutral
          StorageUsageStatus.LowSpace -> BadgeType.Warning
        }
        map[Screen.DIRECTORIES] = TileLiveSummary("${storage.usagePercent}%", type)
      }
    }

    map[Screen.HARDWARE_TESTS] = TileLiveSummary(
      text = context.getString(R.string.hwtest_dashboard_badge),
      badgeType = BadgeType.Good,
    )

    map[Screen.STRESS_TEST] = TileLiveSummary(
      text = context.getString(R.string.stress_dashboard_badge),
      badgeType = BadgeType.Neutral,
    )

    emit(map)
  }.flowOn(Dispatchers.IO)

  private val liveRamFlow: Flow<TileLiveSummary> = flow {
    while (currentCoroutineContext().isActive) {
      val ram = runCatching { systemRepo.readSnapshot().ram }.getOrNull()
      if (ram != null) {
        val badgeType = when (ram.status) {
          RamStatus.Optimal -> BadgeType.Good
          RamStatus.High -> BadgeType.Neutral
          RamStatus.LowMemory -> BadgeType.Warning
        }
        emit(TileLiveSummary("RAM ${ram.usagePercent}%", badgeType))
      }
      delay(3_000L)
    }
  }.flowOn(Dispatchers.IO)

  val summaries: StateFlow<Map<Screen, TileLiveSummary>> = combine(
    staticSummariesFlow,
    liveRamFlow,
    batteryRepo.observeBatteryInfo(currentPollIntervalMs = 5_000L),
    thermalRepo.observeThermalInfo(pollIntervalMs = 5_000L),
    networkRepo.observeNetworkInfo(),
  ) { staticMap, ramSummary, battery, thermal, network ->
    val merged = staticMap.toMutableMap()
    merged[Screen.SYSTEM] = ramSummary

    val batteryBadgeType = when {
      battery.levelPercent <= 15 && battery.chargeStatus != BatteryChargeStatus.Charging -> BadgeType.Warning
      battery.chargeStatus == BatteryChargeStatus.Charging || battery.levelPercent >= 50 -> BadgeType.Good
      else -> BadgeType.Neutral
    }
    val batteryText = if (battery.chargeStatus == BatteryChargeStatus.Charging) {
      "${battery.levelPercent}% ⚡"
    } else {
      "${battery.levelPercent}%"
    }
    merged[Screen.BATTERY] = TileLiveSummary(batteryText, batteryBadgeType)

    val (thermalText, thermalType) = when (thermal.systemLevel) {
      SystemThermalLevel.Optimal -> "Optymalna" to BadgeType.Good
      SystemThermalLevel.Light -> "Lekkie" to BadgeType.Neutral
      SystemThermalLevel.Moderate -> "Nagrzanie" to BadgeType.Warning
      SystemThermalLevel.Severe -> "Throttling" to BadgeType.Warning
      SystemThermalLevel.Critical -> "Krytyczna" to BadgeType.Warning
      SystemThermalLevel.Emergency -> "Alarm" to BadgeType.Warning
      SystemThermalLevel.Shutdown -> "Krytyczna" to BadgeType.Warning
      SystemThermalLevel.UnsupportedApi -> {
        val firstZone = thermal.zones.firstOrNull()
        (firstZone?.temperatureFormatted ?: "OK") to BadgeType.Neutral
      }
    }
    merged[Screen.THERMAL] = TileLiveSummary(thermalText, thermalType)

    val (netText, netType) = when {
      network.wifi.status == WifiConnectionStatus.Connected -> "Wi-Fi" to BadgeType.Good
      network.cellular.isCellularActive -> (network.cellular.networkTypeLabel ?: "Sieć kom.") to BadgeType.Good
      else -> "Offline" to BadgeType.Neutral
    }
    merged[Screen.NETWORK] = TileLiveSummary(netText, netType)

    merged
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000L),
    initialValue = mapOf(
      Screen.ANDROID to TileLiveSummary("Android ${Build.VERSION.RELEASE}", BadgeType.Good),
      Screen.HARDWARE_TESTS to TileLiveSummary(
        text = context.getString(R.string.hwtest_dashboard_badge),
        badgeType = BadgeType.Good,
      ),
      Screen.STRESS_TEST to TileLiveSummary(
        text = context.getString(R.string.stress_dashboard_badge),
        badgeType = BadgeType.Neutral,
      ),
    ),
  )

  companion object {
    fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        DashboardViewModel(context.applicationContext)
      }
    }
  }
}

@Composable
fun DashboardScreen(
  onCategoryClick: (Screen) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val viewModel: DashboardViewModel = viewModel(
    factory = DashboardViewModel.factory(context),
  )
  val liveSummaries by viewModel.summaries.collectAsStateWithLifecycle()
  var searchQuery by rememberSaveable { mutableStateOf("") }

  DashboardScreenContent(
    liveSummaries = liveSummaries,
    searchQuery = searchQuery,
    onSearchQueryChange = { searchQuery = it },
    onCategoryClick = onCategoryClick,
    modifier = modifier,
  )
}

@Composable
private fun DashboardScreenContent(
  liveSummaries: Map<Screen, TileLiveSummary>,
  searchQuery: String,
  onSearchQueryChange: (String) -> Unit,
  onCategoryClick: (Screen) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val filteredResults = remember(searchQuery, context) {
    SearchIndex.filterScreens(
      query = searchQuery,
      titleProvider = { screen -> context.getString(screen.titleRes) },
      descriptionProvider = { screen -> context.getString(screen.descriptionRes) },
    )
  }
  val isSearching = searchQuery.isNotBlank()

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 720.dp),
    ) {
      DashboardSearchBar(
        query = searchQuery,
        onQueryChange = onSearchQueryChange,
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
      )

      LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier
          .fillMaxSize()
          .testTag("dashboard_grid"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
          DashboardHeader(
            isSearching = isSearching,
            matchCount = filteredResults.size,
          )
        }

        if (filteredResults.isEmpty()) {
          item(span = { GridItemSpan(maxLineSpan) }) {
            DashboardSearchEmptyState(
              query = searchQuery.trim(),
              onClearSearch = { onSearchQueryChange("") },
            )
          }
        } else {
          items(
            items = filteredResults,
            key = { result -> result.screen.route },
          ) { result ->
            CategoryTileWithHint(
              result = result,
              summary = liveSummaries[result.screen],
              onClick = { onCategoryClick(result.screen) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DashboardSearchBar(
  query: String,
  onQueryChange: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedTextField(
    value = query,
    onValueChange = onQueryChange,
    modifier = modifier.testTag("dashboard_search_bar"),
    placeholder = {
      Text(
        text = stringResource(R.string.dashboard_search_placeholder),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    },
    leadingIcon = {
      Icon(
        imageVector = Icons.Rounded.Search,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    },
    trailingIcon = {
      if (query.isNotEmpty()) {
        IconButton(
          onClick = { onQueryChange("") },
          modifier = Modifier.testTag("dashboard_search_clear_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = stringResource(R.string.cd_clear_search),
          )
        }
      }
    },
    singleLine = true,
    shape = RoundedCornerShape(28.dp),
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    colors = OutlinedTextFieldDefaults.colors(
      focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
      unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
      focusedBorderColor = MaterialTheme.colorScheme.primary,
      unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
    ),
  )
}

@Composable
private fun DashboardHeader(
  isSearching: Boolean,
  matchCount: Int,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 4.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = stringResource(R.string.dashboard_header_title),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Text(
        text = if (isSearching) {
          stringResource(R.string.dashboard_search_results_count, matchCount)
        } else {
          stringResource(R.string.dashboard_header_subtitle, Screen.entries.size)
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    StatusBadge(
      text = stringResource(R.string.dashboard_badge_offline),
      type = BadgeType.Good,
    )
  }
}

@Composable
private fun DashboardSearchEmptyState(
  query: String,
  onClearSearch: () -> Unit,
) {
  Card(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 8.dp)
      .testTag("dashboard_search_empty_state"),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ),
    border = BorderStroke(
      width = 1.dp,
      color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
    ),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 24.dp, vertical = 28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.SearchOff,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(36.dp),
      )
      Text(
        text = stringResource(R.string.dashboard_search_empty_title),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
      )
      Text(
        text = stringResource(R.string.dashboard_search_empty_desc, query),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      FilledTonalButton(
        onClick = onClearSearch,
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("dashboard_search_empty_clear_button"),
      ) {
        Text(text = stringResource(R.string.dashboard_search_clear_action))
      }
    }
  }
}

@Composable
private fun CategoryTileWithHint(
  result: ScreenSearchResult,
  summary: TileLiveSummary?,
  onClick: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    CategoryTile(
      index = result.displayNumber,
      screen = result.screen,
      summary = summary,
      onClick = onClick,
    )

    if (result.matchedKeywords.isNotEmpty()) {
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("dashboard_match_hint_${result.screen.route}"),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
      ) {
        Text(
          text = stringResource(
            R.string.dashboard_search_match_hint,
            result.matchedKeywords.joinToString(", "),
          ),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
      }
    }
  }
}

@Composable
private fun CategoryTile(
  index: Int,
  screen: Screen,
  summary: TileLiveSummary?,
  onClick: () -> Unit,
) {
  val (iconContainerColor, iconTintColor) = when (screen) {
    Screen.ABOUT ->
      MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    Screen.HARDWARE_TESTS, Screen.STRESS_TEST ->
      MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
    else ->
      MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
  }

  Card(
    onClick = onClick,
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 142.dp)
      .testTag("dashboard_tile_${screen.route}"),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ),
    border = BorderStroke(
      width = 1.dp,
      color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
    ),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(14.dp),
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = iconContainerColor,
        ) {
          Icon(
            imageVector = screen.icon,
            contentDescription = null,
            tint = iconTintColor,
            modifier = Modifier
              .padding(10.dp)
              .size(22.dp),
          )
        }

        if (summary != null) {
          StatusBadge(
            text = summary.text,
            type = summary.badgeType,
            modifier = Modifier.padding(start = 6.dp),
          )
        } else {
          Text(
            text = index.toString().padStart(2, '0'),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = stringResource(screen.titleRes),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = stringResource(screen.descriptionRes),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun DashboardScreenPreview() {
  GearSenseTheme(dynamicColor = false) {
    DashboardScreenContent(
      liveSummaries = mapOf(
        Screen.SYSTEM to TileLiveSummary("RAM 58%", BadgeType.Good),
        Screen.BATTERY to TileLiveSummary("84% ⚡", BadgeType.Good),
        Screen.THERMAL to TileLiveSummary("Optymalna", BadgeType.Good),
        Screen.DISPLAY to TileLiveSummary("120 Hz", BadgeType.Good),
        Screen.NETWORK to TileLiveSummary("Wi-Fi", BadgeType.Good),
      ),
      searchQuery = "",
      onSearchQueryChange = {},
      onCategoryClick = {},
    )
  }
}
