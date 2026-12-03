package com.gearsense.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.gearsense.app.data.AppsRepository
import com.gearsense.app.data.InstalledAppInfo
import com.gearsense.app.ui.components.BadgeType
import com.gearsense.app.ui.components.MetricSectionCard
import com.gearsense.app.ui.components.ReadableInfoRow
import com.gearsense.app.ui.components.StatusBadge
import com.gearsense.app.ui.theme.GearSenseTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppCategoryFilter {
  User,
  System,
}

data class AppsUiState(
  val isLoading: Boolean = true,
  val filter: AppCategoryFilter = AppCategoryFilter.User,
  val searchQuery: String = "",
  val userCount: Int = 0,
  val systemCount: Int = 0,
  val visibleApps: List<InstalledAppInfo> = emptyList(),
)

class AppsViewModel(
  private val repository: AppsRepository,
) : ViewModel() {
  private var allApps: List<InstalledAppInfo> = emptyList()

  private val _uiState = MutableStateFlow(AppsUiState())
  val uiState: StateFlow<AppsUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      val loaded = withContext(Dispatchers.IO) {
        repository.loadInstalledApps()
      }
      allApps = loaded
      val userCount = loaded.count { !it.isSystemApp }
      val systemCount = loaded.size - userCount
      val initialFilter = if (userCount > 0) AppCategoryFilter.User else AppCategoryFilter.System
      _uiState.update { current ->
        current.copy(
          isLoading = false,
          filter = initialFilter,
          userCount = userCount,
          systemCount = systemCount,
          visibleApps = filterApps(loaded, initialFilter, current.searchQuery),
        )
      }
    }
  }

  fun selectFilter(filter: AppCategoryFilter) {
    _uiState.update { current ->
      current.copy(
        filter = filter,
        visibleApps = filterApps(allApps, filter, current.searchQuery),
      )
    }
  }

  fun updateSearchQuery(query: String) {
    _uiState.update { current ->
      current.copy(
        searchQuery = query,
        visibleApps = filterApps(allApps, current.filter, query),
      )
    }
  }

  suspend fun loadIcon(packageName: String): ImageBitmap? {
    return withContext(Dispatchers.IO) {
      repository.loadAppIcon(packageName)
    }
  }

  private fun filterApps(
    source: List<InstalledAppInfo>,
    filter: AppCategoryFilter,
    query: String,
  ): List<InstalledAppInfo> {
    val trimmed = query.trim()
    return source.filter { app ->
      val matchesCategory = when (filter) {
        AppCategoryFilter.User -> !app.isSystemApp
        AppCategoryFilter.System -> app.isSystemApp
      }
      val matchesQuery = trimmed.isEmpty() ||
        app.appName.contains(trimmed, ignoreCase = true) ||
        app.packageName.contains(trimmed, ignoreCase = true)
      matchesCategory && matchesQuery
    }
  }

  companion object {
    fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        AppsViewModel(AppsRepository(context.applicationContext))
      }
    }
  }
}

@Composable
fun AppsScreen(
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val context = LocalContext.current
  val viewModel: AppsViewModel = viewModel(
    factory = AppsViewModel.factory(context),
  )
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  AppsScreenContent(
    state = state,
    onSelectFilter = viewModel::selectFilter,
    onSearchQueryChange = viewModel::updateSearchQuery,
    loadIcon = { pkg -> viewModel.loadIcon(pkg) },
    modifier = modifier,
    onValueCopied = onValueCopied,
  )
}

@Composable
private fun AppsScreenContent(
  state: AppsUiState,
  onSelectFilter: (AppCategoryFilter) -> Unit,
  onSearchQueryChange: (String) -> Unit,
  loadIcon: suspend (String) -> ImageBitmap?,
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val context = LocalContext.current

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 640.dp)
        .testTag("apps_screen"),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChip(
            selected = state.filter == AppCategoryFilter.User,
            onClick = { onSelectFilter(AppCategoryFilter.User) },
            label = { Text(stringResource(R.string.apps_filter_user, state.userCount)) },
            leadingIcon = {
              Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
            },
            modifier = Modifier
              .weight(1f)
              .testTag("apps_filter_user"),
          )

          FilterChip(
            selected = state.filter == AppCategoryFilter.System,
            onClick = { onSelectFilter(AppCategoryFilter.System) },
            label = { Text(stringResource(R.string.apps_filter_system, state.systemCount)) },
            leadingIcon = {
              Icon(
                imageVector = Icons.Rounded.Android,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
            },
            modifier = Modifier
              .weight(1f)
              .testTag("apps_filter_system"),
          )
        }

        OutlinedTextField(
          value = state.searchQuery,
          onValueChange = onSearchQueryChange,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("apps_search_field"),
          placeholder = { Text(stringResource(R.string.apps_search_placeholder)) },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Search,
              contentDescription = null,
            )
          },
          trailingIcon = {
            if (state.searchQuery.isNotEmpty()) {
              IconButton(
                onClick = { onSearchQueryChange("") },
                modifier = Modifier.testTag("apps_search_clear"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = stringResource(R.string.cd_clear_search),
                )
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
        )
      }

      if (state.isLoading) {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator()
        }
      } else if (state.visibleApps.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
          contentAlignment = Alignment.TopCenter,
        ) {
          MetricSectionCard(
            title = stringResource(R.string.apps_empty_title),
            icon = Icons.Rounded.Apps,
          ) {
            ReadableInfoRow(
              label = stringResource(R.string.apps_empty_title),
              value = stringResource(R.string.apps_empty_desc),
              onCopied = onValueCopied,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .testTag("apps_list"),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(
            items = state.visibleApps,
            key = { it.packageName },
          ) { app ->
            InstalledAppCard(
              app = app,
              loadIcon = loadIcon,
              onClick = {
                val copyValue = "${app.appName} (${app.packageName})"
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                clipboard?.setPrimaryClip(ClipData.newPlainText(app.appName, app.packageName))
                if (onValueCopied != null) {
                  onValueCopied(copyValue)
                } else if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
                  Toast.makeText(
                    context,
                    context.getString(R.string.copied_to_clipboard, copyValue),
                    Toast.LENGTH_SHORT,
                  ).show()
                }
              },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun InstalledAppCard(
  app: InstalledAppInfo,
  loadIcon: suspend (String) -> ImageBitmap?,
  onClick: () -> Unit,
) {
  val iconBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = app.packageName) {
    value = loadIcon(app.packageName)
  }

  val targetSdkBadgeType = when {
    app.isLegacyTargetSdk -> BadgeType.Warning
    app.targetSdk >= 34 -> BadgeType.Good
    else -> BadgeType.Neutral
  }

  Card(
    onClick = onClick,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("app_card_${app.packageName}"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ),
    border = BorderStroke(
      width = 1.dp,
      color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
    ),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.size(44.dp),
      ) {
        val bitmap = iconBitmap
        if (bitmap != null) {
          Image(
            bitmap = bitmap,
            contentDescription = app.appName,
            modifier = Modifier
              .fillMaxSize()
              .clip(RoundedCornerShape(12.dp)),
          )
        } else {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Apps,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = app.appName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
              .weight(1f)
              .padding(end = 8.dp),
          )

          StatusBadge(
            text = stringResource(R.string.apps_badge_target_sdk, app.targetSdk),
            type = targetSdkBadgeType,
          )
        }

        Text(
          text = app.packageName,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Text(
          text = stringResource(
            R.string.apps_meta_version_updated,
            app.versionFormatted,
            app.lastUpdateFormatted,
          ),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun AppsScreenPreview() {
  GearSenseTheme(dynamicColor = false) {
    AppsScreenContent(
      state = AppsUiState(
        isLoading = false,
        filter = AppCategoryFilter.User,
        userCount = 2,
        systemCount = 148,
        visibleApps = listOf(
          InstalledAppInfo(
            packageName = "com.gearsense.app",
            appName = "GearSense",
            versionFormatted = "1.0 (1)",
            targetSdk = 35,
            isLegacyTargetSdk = false,
            lastUpdateFormatted = "3 gru 2026",
            isSystemApp = false,
          ),
          InstalledAppInfo(
            packageName = "com.legacy.utility",
            appName = "Legacy Tool",
            versionFormatted = "2.4.1 (24)",
            targetSdk = 28,
            isLegacyTargetSdk = true,
            lastUpdateFormatted = "14 mar 2022",
            isSystemApp = false,
          ),
        ),
      ),
      onSelectFilter = {},
      onSearchQueryChange = {},
      loadIcon = { null },
    )
  }
}
