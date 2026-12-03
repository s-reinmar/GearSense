package com.gearsense.app.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.gearsense.app.data.SystemPropertyEntry
import com.gearsense.app.data.SystemPropertyGroup
import com.gearsense.app.data.SystemPropsRepository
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

enum class SystemPropsFilter {
  All,
  BuildAndGetProp,
  Jvm,
  Environment,
}

data class SystemPropsUiState(
  val isLoading: Boolean = true,
  val searchQuery: String = "",
  val selectedFilter: SystemPropsFilter = SystemPropsFilter.All,
  val isGetPropRestricted: Boolean = false,
  val totalCount: Int = 0,
  val buildCount: Int = 0,
  val jvmCount: Int = 0,
  val envCount: Int = 0,
  val groupedEntries: Map<SystemPropertyGroup, List<SystemPropertyEntry>> = emptyMap(),
)

class SystemPropsViewModel(
  private val repository: SystemPropsRepository,
) : ViewModel() {
  private var allEntries: List<SystemPropertyEntry> = emptyList()
  private var getPropRestricted: Boolean = false

  private val _uiState = MutableStateFlow(SystemPropsUiState())
  val uiState: StateFlow<SystemPropsUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      val loaded = withContext(Dispatchers.IO) {
        repository.loadSystemProperties()
      }
      allEntries = loaded.entries
      getPropRestricted = loaded.isGetPropRestricted
      _uiState.value = buildState(
        query = "",
        filter = SystemPropsFilter.All,
      )
    }
  }

  fun updateQuery(query: String) {
    _uiState.update { current ->
      buildState(query = query, filter = current.selectedFilter)
    }
  }

  fun selectFilter(filter: SystemPropsFilter) {
    _uiState.update { current ->
      buildState(query = current.searchQuery, filter = filter)
    }
  }

  private fun buildState(
    query: String,
    filter: SystemPropsFilter,
  ): SystemPropsUiState {
    val trimmed = query.trim()
    val filtered = allEntries.filter { entry ->
      val matchesGroup = when (filter) {
        SystemPropsFilter.All -> true
        SystemPropsFilter.BuildAndGetProp -> entry.group == SystemPropertyGroup.BuildAndGetProp
        SystemPropsFilter.Jvm -> entry.group == SystemPropertyGroup.Jvm
        SystemPropsFilter.Environment -> entry.group == SystemPropertyGroup.Environment
      }
      val matchesQuery = trimmed.isEmpty() ||
        entry.key.contains(trimmed, ignoreCase = true) ||
        entry.value.contains(trimmed, ignoreCase = true)
      matchesGroup && matchesQuery
    }

    val grouped = linkedMapOf<SystemPropertyGroup, List<SystemPropertyEntry>>()
    SystemPropertyGroup.entries.forEach { group ->
      val items = filtered.filter { it.group == group }
      if (items.isNotEmpty()) {
        grouped[group] = items
      }
    }

    return SystemPropsUiState(
      isLoading = false,
      searchQuery = query,
      selectedFilter = filter,
      isGetPropRestricted = getPropRestricted,
      totalCount = allEntries.size,
      buildCount = allEntries.count { it.group == SystemPropertyGroup.BuildAndGetProp },
      jvmCount = allEntries.count { it.group == SystemPropertyGroup.Jvm },
      envCount = allEntries.count { it.group == SystemPropertyGroup.Environment },
      groupedEntries = grouped,
    )
  }

  companion object {
    val Factory: ViewModelProvider.Factory = viewModelFactory {
      initializer {
        SystemPropsViewModel(SystemPropsRepository())
      }
    }
  }
}

@Composable
fun SystemPropsScreen(
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val viewModel: SystemPropsViewModel = viewModel(factory = SystemPropsViewModel.Factory)
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  SystemPropsScreenContent(
    state = state,
    onQueryChange = viewModel::updateQuery,
    onSelectFilter = viewModel::selectFilter,
    modifier = modifier,
    onValueCopied = onValueCopied,
  )
}

@Composable
private fun SystemPropsScreenContent(
  state: SystemPropsUiState,
  onQueryChange: (String) -> Unit,
  onSelectFilter: (SystemPropsFilter) -> Unit,
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 640.dp)
        .testTag("system_props_screen"),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = state.searchQuery,
          onValueChange = onQueryChange,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("system_props_search"),
          placeholder = { Text(stringResource(R.string.sysprops_search_placeholder)) },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Search,
              contentDescription = null,
            )
          },
          trailingIcon = {
            if (state.searchQuery.isNotEmpty()) {
              IconButton(
                onClick = { onQueryChange("") },
                modifier = Modifier.testTag("system_props_search_clear"),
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

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChip(
            selected = state.selectedFilter == SystemPropsFilter.All,
            onClick = { onSelectFilter(SystemPropsFilter.All) },
            label = { Text(stringResource(R.string.sysprops_filter_all, state.totalCount)) },
            modifier = Modifier.testTag("sysprops_filter_all"),
          )
          FilterChip(
            selected = state.selectedFilter == SystemPropsFilter.BuildAndGetProp,
            onClick = { onSelectFilter(SystemPropsFilter.BuildAndGetProp) },
            label = { Text(stringResource(R.string.sysprops_filter_build, state.buildCount)) },
            modifier = Modifier.testTag("sysprops_filter_build"),
          )
          FilterChip(
            selected = state.selectedFilter == SystemPropsFilter.Jvm,
            onClick = { onSelectFilter(SystemPropsFilter.Jvm) },
            label = { Text(stringResource(R.string.sysprops_filter_jvm, state.jvmCount)) },
            modifier = Modifier.testTag("sysprops_filter_jvm"),
          )
          FilterChip(
            selected = state.selectedFilter == SystemPropsFilter.Environment,
            onClick = { onSelectFilter(SystemPropsFilter.Environment) },
            label = { Text(stringResource(R.string.sysprops_filter_env, state.envCount)) },
            modifier = Modifier.testTag("sysprops_filter_env"),
          )
        }
      }

      if (state.isLoading) {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator()
        }
      } else if (state.groupedEntries.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
          contentAlignment = Alignment.TopCenter,
        ) {
          MetricSectionCard(
            title = stringResource(R.string.sysprops_empty_title),
            icon = Icons.Rounded.Description,
          ) {
            ReadableInfoRow(
              label = stringResource(R.string.sysprops_empty_title),
              value = stringResource(R.string.sysprops_empty_desc),
              onCopied = onValueCopied,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .testTag("system_props_list"),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          if (state.isGetPropRestricted &&
            (state.selectedFilter == SystemPropsFilter.All || state.selectedFilter == SystemPropsFilter.BuildAndGetProp) &&
            state.searchQuery.isBlank()
          ) {
            item(key = "getprop_notice") {
              MetricSectionCard(
                title = stringResource(R.string.sysprops_getprop_restricted_label),
                icon = Icons.Rounded.Terminal,
                headerBadge = {
                  StatusBadge(
                    text = stringResource(R.string.cpu_sysfs_restricted_badge),
                    type = BadgeType.Neutral,
                  )
                },
              ) {
                ReadableInfoRow(
                  label = stringResource(R.string.sysprops_getprop_restricted_label),
                  value = stringResource(R.string.value_restricted_by_android),
                  description = stringResource(R.string.sysprops_getprop_restricted_desc),
                  onCopied = onValueCopied,
                )
              }
            }
          }

          state.groupedEntries.forEach { (group, entries) ->
            item(key = "group_${group.name}") {
              val (groupTitle, groupIcon) = when (group) {
                SystemPropertyGroup.BuildAndGetProp ->
                  stringResource(R.string.sysprops_group_build) to Icons.Rounded.Build
                SystemPropertyGroup.Jvm ->
                  stringResource(R.string.sysprops_group_jvm) to Icons.Rounded.Code
                SystemPropertyGroup.Environment ->
                  stringResource(R.string.sysprops_group_env) to Icons.Rounded.Terminal
              }

              MetricSectionCard(
                title = groupTitle,
                icon = groupIcon,
                headerBadge = {
                  StatusBadge(
                    text = entries.size.toString(),
                    type = BadgeType.Neutral,
                  )
                },
              ) {
                entries.forEach { entry ->
                  ReadableInfoRow(
                    label = entry.key,
                    value = entry.value,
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
private fun SystemPropsScreenPreview() {
  GearSenseTheme(dynamicColor = false) {
    SystemPropsScreenContent(
      state = SystemPropsUiState(
        isLoading = false,
        totalCount = 3,
        buildCount = 1,
        jvmCount = 1,
        envCount = 1,
        groupedEntries = linkedMapOf(
          SystemPropertyGroup.BuildAndGetProp to listOf(
            SystemPropertyEntry("1", "Build.MODEL", "Pixel 9 Pro", SystemPropertyGroup.BuildAndGetProp),
          ),
          SystemPropertyGroup.Jvm to listOf(
            SystemPropertyEntry("2", "java.vm.name", "Dalvik", SystemPropertyGroup.Jvm),
          ),
          SystemPropertyGroup.Environment to listOf(
            SystemPropertyEntry("3", "ANDROID_ROOT", "/system", SystemPropertyGroup.Environment),
          ),
        ),
      ),
      onQueryChange = {},
      onSelectFilter = {},
    )
  }
}
