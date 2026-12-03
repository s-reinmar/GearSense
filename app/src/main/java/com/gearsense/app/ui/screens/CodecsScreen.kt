package com.gearsense.app.ui.screens

import android.content.res.Configuration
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Input
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Output
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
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
import com.gearsense.app.data.CodecDirection
import com.gearsense.app.data.CodecMediaType
import com.gearsense.app.data.CodecsRepository
import com.gearsense.app.data.MediaCodecItem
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

data class CodecsUiState(
  val isLoading: Boolean = true,
  val selectedMediaType: CodecMediaType = CodecMediaType.Video,
  val selectedDirection: CodecDirection = CodecDirection.Decoder,
  val videoCount: Int = 0,
  val audioCount: Int = 0,
  val decoderCount: Int = 0,
  val encoderCount: Int = 0,
  val hardwareCount: Int = 0,
  val softwareCount: Int = 0,
  val groupedCodecs: Map<String, List<MediaCodecItem>> = emptyMap(),
)

class CodecsViewModel(
  private val repository: CodecsRepository,
) : ViewModel() {
  private var allCodecs: List<MediaCodecItem> = emptyList()

  private val _uiState = MutableStateFlow(CodecsUiState())
  val uiState: StateFlow<CodecsUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      val loaded = withContext(Dispatchers.IO) {
        repository.loadCodecs()
      }
      allCodecs = loaded
      _uiState.value = buildState(
        source = loaded,
        mediaType = CodecMediaType.Video,
        direction = CodecDirection.Decoder,
      )
    }
  }

  fun selectMediaType(mediaType: CodecMediaType) {
    _uiState.update { current ->
      buildState(allCodecs, mediaType, current.selectedDirection)
    }
  }

  fun selectDirection(direction: CodecDirection) {
    _uiState.update { current ->
      buildState(allCodecs, current.selectedMediaType, direction)
    }
  }

  private fun buildState(
    source: List<MediaCodecItem>,
    mediaType: CodecMediaType,
    direction: CodecDirection,
  ): CodecsUiState {
    val videoCount = source.count { it.mediaType == CodecMediaType.Video }
    val audioCount = source.count { it.mediaType == CodecMediaType.Audio }
    val forMediaType = source.filter { it.mediaType == mediaType }
    val decoderCount = forMediaType.count { it.direction == CodecDirection.Decoder }
    val encoderCount = forMediaType.count { it.direction == CodecDirection.Encoder }
    val visible = forMediaType.filter { it.direction == direction }
    val hwCount = visible.count { it.isHardwareAccelerated }
    val swCount = visible.size - hwCount

    val grouped = linkedMapOf<String, List<MediaCodecItem>>()
    visible.groupBy { it.readableFormat }.forEach { (format, items) ->
      grouped[format] = items
    }

    return CodecsUiState(
      isLoading = false,
      selectedMediaType = mediaType,
      selectedDirection = direction,
      videoCount = videoCount,
      audioCount = audioCount,
      decoderCount = decoderCount,
      encoderCount = encoderCount,
      hardwareCount = hwCount,
      softwareCount = swCount,
      groupedCodecs = grouped,
    )
  }

  companion object {
    val Factory: ViewModelProvider.Factory = viewModelFactory {
      initializer {
        CodecsViewModel(CodecsRepository())
      }
    }
  }
}

@Composable
fun CodecsScreen(
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val viewModel: CodecsViewModel = viewModel(factory = CodecsViewModel.Factory)
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  CodecsScreenContent(
    state = state,
    onSelectMediaType = viewModel::selectMediaType,
    onSelectDirection = viewModel::selectDirection,
    modifier = modifier,
    onValueCopied = onValueCopied,
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CodecsScreenContent(
  state: CodecsUiState,
  onSelectMediaType: (CodecMediaType) -> Unit,
  onSelectDirection: (CodecDirection) -> Unit,
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val selectedTabIndex = if (state.selectedMediaType == CodecMediaType.Video) 0 else 1
  val hwBadgeLabel = stringResource(R.string.codecs_badge_hw)
  val swBadgeLabel = stringResource(R.string.codecs_badge_sw)
  val formatIcon = if (state.selectedMediaType == CodecMediaType.Video) {
    Icons.Rounded.Movie
  } else {
    Icons.Rounded.Audiotrack
  }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 640.dp)
        .testTag("codecs_screen"),
    ) {
      PrimaryTabRow(selectedTabIndex = selectedTabIndex) {
        Tab(
          selected = state.selectedMediaType == CodecMediaType.Video,
          onClick = { onSelectMediaType(CodecMediaType.Video) },
          text = { Text(stringResource(R.string.codecs_tab_video, state.videoCount)) },
          icon = {
            Icon(
              imageVector = Icons.Rounded.Movie,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          },
          modifier = Modifier.testTag("codecs_tab_video"),
        )
        Tab(
          selected = state.selectedMediaType == CodecMediaType.Audio,
          onClick = { onSelectMediaType(CodecMediaType.Audio) },
          text = { Text(stringResource(R.string.codecs_tab_audio, state.audioCount)) },
          icon = {
            Icon(
              imageVector = Icons.Rounded.Audiotrack,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          },
          modifier = Modifier.testTag("codecs_tab_audio"),
        )
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = state.selectedDirection == CodecDirection.Decoder,
          onClick = { onSelectDirection(CodecDirection.Decoder) },
          label = { Text(stringResource(R.string.codecs_filter_decoders, state.decoderCount)) },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Input,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          },
          modifier = Modifier
            .weight(1f)
            .testTag("codecs_filter_decoder"),
        )
        FilterChip(
          selected = state.selectedDirection == CodecDirection.Encoder,
          onClick = { onSelectDirection(CodecDirection.Encoder) },
          label = { Text(stringResource(R.string.codecs_filter_encoders, state.encoderCount)) },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Output,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          },
          modifier = Modifier
            .weight(1f)
            .testTag("codecs_filter_encoder"),
        )
      }

      if (state.isLoading) {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator()
        }
      } else if (state.groupedCodecs.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
          contentAlignment = Alignment.TopCenter,
        ) {
          MetricSectionCard(
            title = stringResource(R.string.codecs_empty_title),
            icon = formatIcon,
          ) {
            ReadableInfoRow(
              label = stringResource(R.string.codecs_empty_title),
              value = stringResource(R.string.codecs_empty_desc),
              onCopied = onValueCopied,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .testTag("codecs_list"),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          item(key = "codecs_summary") {
            MetricSectionCard(
              title = stringResource(R.string.codecs_summary_title),
              icon = Icons.Rounded.Tune,
              headerBadge = {
                StatusBadge(
                  text = "${state.hardwareCount} HW",
                  type = if (state.hardwareCount > 0) BadgeType.Good else BadgeType.Neutral,
                )
              },
            ) {
              ReadableInfoRow(
                label = stringResource(R.string.codecs_summary_label),
                value = stringResource(
                  R.string.codecs_summary_value,
                  state.hardwareCount,
                  state.softwareCount,
                ),
                description = stringResource(R.string.codecs_summary_desc),
                onCopied = onValueCopied,
              )
            }
          }

          state.groupedCodecs.forEach { (formatName, codecs) ->
            item(key = "format_$formatName") {
              val hasHardware = codecs.any { it.isHardwareAccelerated }
              MetricSectionCard(
                title = formatName,
                icon = formatIcon,
                headerBadge = {
                  StatusBadge(
                    text = if (hasHardware) hwBadgeLabel else swBadgeLabel,
                    type = if (hasHardware) BadgeType.Good else BadgeType.Neutral,
                  )
                },
              ) {
                codecs.forEach { codec ->
                  ReadableInfoRow(
                    label = if (codec.isHardwareAccelerated) hwBadgeLabel else swBadgeLabel,
                    value = codec.codecName,
                    description = stringResource(R.string.codecs_desc_mime, codec.mimeType),
                    badge = if (codec.isHardwareAccelerated) hwBadgeLabel else swBadgeLabel,
                    badgeType = if (codec.isHardwareAccelerated) BadgeType.Good else BadgeType.Neutral,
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
private fun CodecsScreenPreview() {
  GearSenseTheme(dynamicColor = false) {
    CodecsScreenContent(
      state = CodecsUiState(
        isLoading = false,
        selectedMediaType = CodecMediaType.Video,
        selectedDirection = CodecDirection.Decoder,
        videoCount = 16,
        audioCount = 18,
        decoderCount = 10,
        encoderCount = 6,
        hardwareCount = 2,
        softwareCount = 1,
        groupedCodecs = linkedMapOf(
          "AV1" to listOf(
            MediaCodecItem(
              id = "1",
              codecName = "c2.exynos.av1.decoder",
              mimeType = "video/av01",
              readableFormat = "AV1",
              mediaType = CodecMediaType.Video,
              direction = CodecDirection.Decoder,
              isHardwareAccelerated = true,
            ),
            MediaCodecItem(
              id = "2",
              codecName = "c2.android.av1.decoder",
              mimeType = "video/av01",
              readableFormat = "AV1",
              mediaType = CodecMediaType.Video,
              direction = CodecDirection.Decoder,
              isHardwareAccelerated = false,
            ),
          ),
          "H.265 (HEVC)" to listOf(
            MediaCodecItem(
              id = "3",
              codecName = "c2.exynos.hevc.decoder",
              mimeType = "video/hevc",
              readableFormat = "H.265 (HEVC)",
              mediaType = CodecMediaType.Video,
              direction = CodecDirection.Decoder,
              isHardwareAccelerated = true,
            ),
          ),
        ),
      ),
      onSelectMediaType = {},
      onSelectDirection = {},
    )
  }
}
