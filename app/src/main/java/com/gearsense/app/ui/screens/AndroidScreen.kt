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
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Security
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
import com.gearsense.app.data.AndroidSystemInfo
import com.gearsense.app.data.AndroidSystemRepository
import com.gearsense.app.data.EncryptionState
import com.gearsense.app.ui.components.BadgeType
import com.gearsense.app.ui.components.MetricSectionCard
import com.gearsense.app.ui.components.ReadableInfoRow
import com.gearsense.app.ui.components.StatusBadge
import com.gearsense.app.ui.theme.GearSenseTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AndroidSystemViewModel(
  repository: AndroidSystemRepository,
) : ViewModel() {
  private val _uiState = MutableStateFlow(repository.readAndroidSystemInfo())
  val uiState: StateFlow<AndroidSystemInfo> = _uiState.asStateFlow()

  companion object {
    fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        AndroidSystemViewModel(AndroidSystemRepository(context.applicationContext))
      }
    }
  }
}

@Composable
fun AndroidScreen(
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val context = LocalContext.current
  val viewModel: AndroidSystemViewModel = viewModel(
    factory = AndroidSystemViewModel.factory(context),
  )
  val info by viewModel.uiState.collectAsStateWithLifecycle()

  AndroidScreenContent(
    info = info,
    modifier = modifier,
    onValueCopied = onValueCopied,
  )
}

@Composable
private fun AndroidScreenContent(
  info: AndroidSystemInfo,
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val supportedLabel = stringResource(R.string.badge_supported)
  val unsupportedLabel = stringResource(R.string.badge_unsupported)
  val enabledLabel = stringResource(R.string.android_badge_enabled)
  val disabledLabel = stringResource(R.string.android_badge_disabled)

  val (encryptionValue, encryptionBadge, encryptionBadgeType) = when (info.encryptionState) {
    EncryptionState.ActiveFbe -> Triple(
      stringResource(R.string.android_encryption_active_fbe),
      stringResource(R.string.android_badge_encrypted),
      BadgeType.Good,
    )
    EncryptionState.ActiveFde -> Triple(
      stringResource(R.string.android_encryption_active_fde),
      stringResource(R.string.android_badge_encrypted),
      BadgeType.Good,
    )
    EncryptionState.Active -> Triple(
      stringResource(R.string.android_encryption_active),
      stringResource(R.string.android_badge_encrypted),
      BadgeType.Good,
    )
    EncryptionState.Inactive -> Triple(
      stringResource(R.string.android_encryption_inactive),
      stringResource(R.string.android_badge_unencrypted),
      BadgeType.Warning,
    )
    EncryptionState.Unsupported -> Triple(
      stringResource(R.string.android_encryption_unsupported),
      unsupportedLabel,
      BadgeType.Neutral,
    )
  }

  val abValue = when {
    info.abSeamlessSupported && !info.activeAbSlot.isNullOrBlank() ->
      "$supportedLabel (aktywny slot ${info.activeAbSlot})"
    info.abSeamlessSupported -> supportedLabel
    else -> unsupportedLabel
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
        .testTag("android_screen"),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      MetricSectionCard(
        title = stringResource(R.string.android_card_system),
        icon = Icons.Rounded.Android,
        headerBadge = {
          StatusBadge(
            text = "API ${info.apiLevel}",
            type = BadgeType.Good,
          )
        },
      ) {
        ReadableInfoRow(
          label = stringResource(R.string.android_label_version),
          value = info.androidVersionDisplay,
          badge = info.androidReleaseRaw,
          badgeType = BadgeType.Good,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.android_label_api),
          value = "API ${info.apiLevel}",
          description = stringResource(R.string.android_desc_api),
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.android_label_security_patch),
          value = info.securityPatchFormatted ?: stringResource(R.string.value_unavailable),
          description = if (info.securityPatchRaw != null) {
            "${stringResource(R.string.android_desc_security_patch)} (${info.securityPatchRaw})"
          } else {
            stringResource(R.string.android_desc_security_patch)
          },
          badge = info.securityPatchRaw,
          badgeType = if (info.securityPatchRaw != null) BadgeType.Neutral else BadgeType.Warning,
          onCopied = onValueCopied,
        )
      }

      MetricSectionCard(
        title = stringResource(R.string.android_card_features),
        icon = Icons.Rounded.Security,
      ) {
        ReadableInfoRow(
          label = stringResource(R.string.android_label_treble),
          value = if (info.trebleSupported) supportedLabel else unsupportedLabel,
          description = stringResource(R.string.android_desc_treble),
          badge = if (info.trebleSupported) supportedLabel else unsupportedLabel,
          badgeType = if (info.trebleSupported) BadgeType.Good else BadgeType.Neutral,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.android_label_ab),
          value = abValue,
          description = stringResource(R.string.android_desc_ab),
          badge = if (info.abSeamlessSupported) supportedLabel else unsupportedLabel,
          badgeType = if (info.abSeamlessSupported) BadgeType.Good else BadgeType.Neutral,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.android_label_gms),
          value = info.playServicesVersionShort ?: stringResource(R.string.android_gms_not_installed),
          description = info.playServicesVersionFull ?: stringResource(R.string.android_desc_gms),
          badge = if (info.playServicesVersionShort != null) {
            stringResource(R.string.android_badge_installed)
          } else {
            unsupportedLabel
          },
          badgeType = if (info.playServicesVersionShort != null) BadgeType.Good else BadgeType.Neutral,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.android_label_encryption),
          value = encryptionValue,
          description = stringResource(R.string.android_desc_encryption),
          badge = encryptionBadge,
          badgeType = encryptionBadgeType,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.android_label_timezone),
          value = info.timeZoneDisplay,
          badge = info.timeZoneOffsetBadge,
          badgeType = BadgeType.Neutral,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.android_label_language),
          value = info.languageDisplay,
          badge = info.languageTagBadge,
          badgeType = BadgeType.Neutral,
          onCopied = onValueCopied,
        )
      }

      MetricSectionCard(
        title = stringResource(R.string.android_card_developer),
        icon = Icons.Rounded.Code,
        headerBadge = {
          StatusBadge(
            text = if (info.usbDebuggingEnabled) enabledLabel else disabledLabel,
            type = if (info.usbDebuggingEnabled) BadgeType.Warning else BadgeType.Good,
          )
        },
      ) {
        ReadableInfoRow(
          label = stringResource(R.string.android_label_dev_options),
          value = if (info.developerOptionsEnabled) enabledLabel else disabledLabel,
          description = stringResource(R.string.android_desc_dev_options),
          badge = if (info.developerOptionsEnabled) enabledLabel else disabledLabel,
          badgeType = if (info.developerOptionsEnabled) BadgeType.Neutral else BadgeType.Good,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.android_label_usb_debug),
          value = if (info.usbDebuggingEnabled) enabledLabel else disabledLabel,
          description = if (info.usbDebuggingEnabled) {
            stringResource(R.string.android_desc_usb_debug_on)
          } else {
            stringResource(R.string.android_desc_usb_debug_off)
          },
          badge = if (info.usbDebuggingEnabled) enabledLabel else disabledLabel,
          badgeType = if (info.usbDebuggingEnabled) BadgeType.Warning else BadgeType.Good,
          onCopied = onValueCopied,
        )
      }
    }
  }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun AndroidScreenPreview() {
  GearSenseTheme(dynamicColor = false) {
    AndroidScreenContent(
      info = AndroidSystemInfo(
        androidVersionDisplay = "Android 15 (Vanilla Ice Cream)",
        androidReleaseRaw = "15",
        apiLevel = 35,
        securityPatchRaw = "2026-11-05",
        securityPatchFormatted = "5 listopada 2026",
        trebleSupported = true,
        abSeamlessSupported = true,
        activeAbSlot = "A",
        playServicesVersionShort = "24.46.31",
        playServicesVersionFull = "24.46.31 (190400-697024102)",
        encryptionState = EncryptionState.ActiveFbe,
        timeZoneDisplay = "Europe/Warsaw (CET)",
        timeZoneOffsetBadge = "UTC+1",
        languageDisplay = "Polski (Polska)",
        languageTagBadge = "pl-PL",
        developerOptionsEnabled = true,
        usbDebuggingEnabled = false,
      ),
    )
  }
}
