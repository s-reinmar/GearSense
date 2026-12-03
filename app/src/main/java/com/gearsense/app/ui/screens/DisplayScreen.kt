package com.gearsense.app.ui.screens

import android.content.Context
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
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.HdrOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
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
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.gearsense.app.data.DisplayInfo
import com.gearsense.app.data.DisplayModeInfo
import com.gearsense.app.data.DisplayRepository
import com.gearsense.app.ui.components.BadgeType
import com.gearsense.app.ui.components.MetricSectionCard
import com.gearsense.app.ui.components.ReadableInfoRow
import com.gearsense.app.ui.components.StatusBadge
import com.gearsense.app.ui.theme.GearSenseTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class DisplayViewModel(
  repository: DisplayRepository,
) : ViewModel() {
  private val _uiState = MutableStateFlow(repository.readDisplayInfo())
  val uiState: StateFlow<DisplayInfo> = _uiState.asStateFlow()

  companion object {
    fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        DisplayViewModel(DisplayRepository(context.applicationContext))
      }
    }
  }
}

@Composable
fun DisplayScreen(
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val context = LocalContext.current
  val viewModel: DisplayViewModel = viewModel(
    factory = DisplayViewModel.factory(context),
  )
  val displayInfo by viewModel.uiState.collectAsStateWithLifecycle()

  DisplayScreenContent(
    displayInfo = displayInfo,
    modifier = modifier,
    onValueCopied = onValueCopied,
  )
}

@Composable
private fun DisplayScreenContent(
  displayInfo: DisplayInfo,
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val isHighRefresh = displayInfo.currentRefreshRateHz >= 89.5f
  val refreshBadgeText = if (isHighRefresh) {
    stringResource(R.string.display_badge_high_hz)
  } else {
    stringResource(R.string.display_badge_standard_hz)
  }
  val refreshBadgeType = if (isHighRefresh) BadgeType.Good else BadgeType.Neutral

  val supportedLabel = stringResource(R.string.badge_supported)
  val unsupportedLabel = stringResource(R.string.badge_unsupported)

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
        .testTag("display_screen"),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      MetricSectionCard(
        title = stringResource(R.string.display_card_geometry),
        icon = Icons.Rounded.AspectRatio,
        headerBadge = {
          StatusBadge(
            text = displayInfo.densityBucket,
            type = BadgeType.Neutral,
          )
        },
      ) {
        ReadableInfoRow(
          label = stringResource(R.string.display_label_resolution),
          value = displayInfo.resolutionFormatted,
          description = stringResource(R.string.display_desc_resolution, displayInfo.aspectRatioLabel),
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.display_label_diagonal),
          value = displayInfo.diagonalInchesFormatted,
          description = stringResource(R.string.display_desc_diagonal),
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.display_label_dpi),
          value = "${displayInfo.densityDpi} dpi (${displayInfo.densityBucket})",
          description = stringResource(R.string.display_desc_dpi, displayInfo.actualPpi),
          badge = displayInfo.densityBucket,
          badgeType = BadgeType.Neutral,
          onCopied = onValueCopied,
        )
      }

      MetricSectionCard(
        title = stringResource(R.string.display_card_refresh),
        icon = Icons.Rounded.Refresh,
        headerBadge = {
          StatusBadge(
            text = displayInfo.currentRefreshRateFormatted,
            type = refreshBadgeType,
          )
        },
      ) {
        ReadableInfoRow(
          label = stringResource(R.string.display_label_refresh_current),
          value = displayInfo.currentRefreshRateFormatted,
          description = stringResource(R.string.display_desc_refresh_current),
          badge = refreshBadgeText,
          badgeType = refreshBadgeType,
          onCopied = onValueCopied,
        )

        displayInfo.supportedModes.forEachIndexed { index, mode ->
          ReadableInfoRow(
            label = stringResource(R.string.display_label_supported_mode, index + 1),
            value = "${mode.resolutionFormatted} · ${mode.refreshRateFormatted}",
            badge = if (mode.isActive) stringResource(R.string.display_badge_active_mode) else null,
            badgeType = if (mode.isActive) BadgeType.Good else BadgeType.Neutral,
            onCopied = onValueCopied,
          )
        }
      }

      MetricSectionCard(
        title = stringResource(R.string.display_card_color_hdr),
        icon = Icons.Rounded.HdrOn,
        headerBadge = {
          StatusBadge(
            text = if (displayInfo.supportsAnyHdr) {
              stringResource(R.string.display_badge_hdr_active)
            } else {
              stringResource(R.string.display_badge_sdr_only)
            },
            type = if (displayInfo.supportsAnyHdr) BadgeType.Good else BadgeType.Neutral,
          )
        },
      ) {
        ReadableInfoRow(
          label = stringResource(R.string.display_label_hdr10),
          value = if (displayInfo.supportsHdr10) supportedLabel else unsupportedLabel,
          description = stringResource(R.string.display_desc_hdr10),
          badge = if (displayInfo.supportsHdr10) supportedLabel else unsupportedLabel,
          badgeType = if (displayInfo.supportsHdr10) BadgeType.Good else BadgeType.Neutral,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.display_label_dolby_vision),
          value = if (displayInfo.supportsDolbyVision) supportedLabel else unsupportedLabel,
          description = stringResource(R.string.display_desc_dolby_vision),
          badge = if (displayInfo.supportsDolbyVision) supportedLabel else unsupportedLabel,
          badgeType = if (displayInfo.supportsDolbyVision) BadgeType.Good else BadgeType.Neutral,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.display_label_hdr_other),
          value = if (displayInfo.otherHdrFormats.isNotEmpty()) {
            displayInfo.otherHdrFormats.joinToString(", ")
          } else {
            stringResource(R.string.display_hdr_other_none)
          },
          badge = if (displayInfo.otherHdrFormats.isNotEmpty()) supportedLabel else unsupportedLabel,
          badgeType = if (displayInfo.otherHdrFormats.isNotEmpty()) BadgeType.Good else BadgeType.Neutral,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.display_label_wide_color),
          value = if (displayInfo.supportsWideColorGamut) {
            stringResource(R.string.display_value_wide_color_yes)
          } else {
            stringResource(R.string.display_value_wide_color_no)
          },
          description = stringResource(R.string.display_desc_wide_color),
          badge = if (displayInfo.supportsWideColorGamut) supportedLabel else unsupportedLabel,
          badgeType = if (displayInfo.supportsWideColorGamut) BadgeType.Good else BadgeType.Neutral,
          onCopied = onValueCopied,
        )
      }
    }
  }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun DisplayScreenPreview() {
  GearSenseTheme(dynamicColor = false) {
    DisplayScreenContent(
      displayInfo = DisplayInfo(
        widthPx = 1080,
        heightPx = 2400,
        resolutionFormatted = "1080 × 2400 px",
        aspectRatioLabel = "20:9",
        diagonalInchesFormatted = "6,36″",
        densityDpi = 420,
        densityBucket = "xxhdpi",
        actualPpi = 413,
        currentRefreshRateHz = 120f,
        currentRefreshRateFormatted = "120 Hz",
        supportedModes = listOf(
          DisplayModeInfo(1, 1080, 2400, 120f, "120 Hz", "1080 × 2400 px", true),
          DisplayModeInfo(2, 1080, 2400, 60f, "60 Hz", "1080 × 2400 px", false),
        ),
        supportsHdr10 = true,
        supportsDolbyVision = false,
        otherHdrFormats = listOf("HDR10+", "HLG"),
        supportsAnyHdr = true,
        supportsWideColorGamut = true,
      ),
    )
  }
}
