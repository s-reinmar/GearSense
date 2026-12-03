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
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.VideogameAsset
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.gearsense.app.data.Camera2LevelTier
import com.gearsense.app.data.CameraFacing
import com.gearsense.app.data.CameraLensInfo
import com.gearsense.app.data.DevicesInfo
import com.gearsense.app.data.DevicesRepository
import com.gearsense.app.data.GpuInfo
import com.gearsense.app.data.HardwareModulesInfo
import com.gearsense.app.ui.components.BadgeType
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

class DevicesViewModel(
  private val repository: DevicesRepository,
) : ViewModel() {
  private val _uiState = MutableStateFlow<DevicesInfo?>(null)
  val uiState: StateFlow<DevicesInfo?> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      val snapshot = withContext(Dispatchers.Default) {
        repository.readDevicesInfo()
      }
      _uiState.value = snapshot
    }
  }

  companion object {
    fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        DevicesViewModel(DevicesRepository(context.applicationContext))
      }
    }
  }
}

@Composable
fun DevicesScreen(
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val context = LocalContext.current
  val viewModel: DevicesViewModel = viewModel(
    factory = DevicesViewModel.factory(context),
  )
  val devicesInfo by viewModel.uiState.collectAsStateWithLifecycle()

  val current = devicesInfo
  if (current == null) {
    Box(
      modifier = modifier.fillMaxSize(),
      contentAlignment = Alignment.Center,
    ) {
      CircularProgressIndicator()
    }
  } else {
    DevicesScreenContent(
      info = current,
      modifier = modifier,
      onValueCopied = onValueCopied,
    )
  }
}

@Composable
private fun DevicesScreenContent(
  info: DevicesInfo,
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val availableLabel = stringResource(R.string.devices_badge_available)
  val missingLabel = stringResource(R.string.devices_badge_missing)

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
        .testTag("devices_screen"),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      MetricSectionCard(
        title = stringResource(R.string.devices_card_gpu),
        icon = Icons.Rounded.VideogameAsset,
        headerBadge = {
          StatusBadge(
            text = info.gpu.vulkanVersionLabel ?: missingLabel,
            type = if (info.gpu.vulkanSupported) BadgeType.Good else BadgeType.Neutral,
          )
        },
      ) {
        ReadableInfoRow(
          label = stringResource(R.string.devices_label_gpu_renderer),
          value = info.gpu.renderer ?: stringResource(R.string.value_unavailable),
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.devices_label_gpu_vendor),
          value = info.gpu.vendor ?: stringResource(R.string.value_unavailable),
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.devices_label_opengl),
          value = info.gpu.openGlEsVersion,
          onCopied = onValueCopied,
        )
        ReadableInfoRow(
          label = stringResource(R.string.devices_label_vulkan),
          value = info.gpu.vulkanVersionLabel ?: missingLabel,
          description = if (info.gpu.vulkanSupported) {
            stringResource(R.string.devices_desc_vulkan_supported, info.gpu.vulkanHardwareLevel ?: 0)
          } else {
            stringResource(R.string.devices_desc_vulkan_unsupported)
          },
          badge = if (info.gpu.vulkanSupported) availableLabel else missingLabel,
          badgeType = if (info.gpu.vulkanSupported) BadgeType.Good else BadgeType.Neutral,
          onCopied = onValueCopied,
        )
      }

      MetricSectionCard(
        title = stringResource(R.string.devices_card_cameras),
        icon = Icons.Rounded.CameraAlt,
        headerBadge = {
          StatusBadge(
            text = stringResource(R.string.devices_cameras_count, info.cameras.size),
            type = if (info.cameras.isNotEmpty()) BadgeType.Good else BadgeType.Neutral,
          )
        },
      ) {
        if (info.cameras.isEmpty()) {
          ReadableInfoRow(
            label = stringResource(R.string.devices_card_cameras),
            value = stringResource(R.string.devices_cameras_none),
            onCopied = onValueCopied,
          )
        } else {
          info.cameras.forEach { lens ->
            val (facingTitle, facingBadge) = when (lens.facing) {
              CameraFacing.Back ->
                stringResource(R.string.devices_camera_back) to stringResource(R.string.devices_camera_badge_back)
              CameraFacing.Front ->
                stringResource(R.string.devices_camera_front) to stringResource(R.string.devices_camera_badge_front)
              CameraFacing.External ->
                stringResource(R.string.devices_camera_external) to stringResource(R.string.devices_camera_badge_external)
            }
            val levelBadgeType = when (lens.camera2LevelTier) {
              Camera2LevelTier.High -> BadgeType.Good
              Camera2LevelTier.Standard -> BadgeType.Neutral
              Camera2LevelTier.Legacy -> BadgeType.Warning
            }
            val mainValue = if (lens.resolutionFormatted != null) {
              "${lens.megapixelsFormatted} (${lens.resolutionFormatted})"
            } else {
              lens.megapixelsFormatted
            }

            ReadableInfoRow(
              label = "$facingTitle · ID ${lens.cameraId}",
              value = mainValue,
              description = stringResource(
                R.string.devices_camera_details,
                lens.aperturesFormatted,
                lens.focalLengthsFormatted,
                lens.camera2LevelLabel,
              ),
              badge = facingBadge,
              badgeType = levelBadgeType,
              onCopied = onValueCopied,
            )
          }
        }
      }

      MetricSectionCard(
        title = stringResource(R.string.devices_card_modules),
        icon = Icons.Rounded.DevicesOther,
      ) {
        ModuleStatusRow(
          label = stringResource(R.string.devices_module_nfc),
          available = info.modules.hasNfc,
          description = if (info.modules.hasNfcHce) {
            stringResource(R.string.devices_module_nfc_hce_desc)
          } else {
            stringResource(R.string.devices_module_nfc_desc)
          },
          availableLabel = availableLabel,
          missingLabel = missingLabel,
          onValueCopied = onValueCopied,
        )
        ModuleStatusRow(
          label = stringResource(R.string.devices_module_ble),
          available = info.modules.hasBluetoothLe,
          description = stringResource(R.string.devices_module_ble_desc),
          availableLabel = availableLabel,
          missingLabel = missingLabel,
          onValueCopied = onValueCopied,
        )
        ModuleStatusRow(
          label = stringResource(R.string.devices_module_biometrics),
          available = info.modules.hasBiometrics,
          description = if (info.modules.biometricTypes.isNotEmpty()) {
            info.modules.biometricTypes.joinToString(", ")
          } else {
            stringResource(R.string.devices_module_biometrics_none_desc)
          },
          availableLabel = availableLabel,
          missingLabel = missingLabel,
          onValueCopied = onValueCopied,
        )
        ModuleStatusRow(
          label = stringResource(R.string.devices_module_esim),
          available = info.modules.hasEsim,
          description = stringResource(R.string.devices_module_esim_desc),
          availableLabel = availableLabel,
          missingLabel = missingLabel,
          onValueCopied = onValueCopied,
        )
        ModuleStatusRow(
          label = stringResource(R.string.devices_module_gps),
          available = info.modules.hasGps,
          description = stringResource(R.string.devices_module_gps_desc),
          availableLabel = availableLabel,
          missingLabel = missingLabel,
          onValueCopied = onValueCopied,
        )
        ModuleStatusRow(
          label = stringResource(R.string.devices_module_usb_otg),
          available = info.modules.hasUsbOtg,
          description = stringResource(R.string.devices_module_usb_otg_desc),
          availableLabel = availableLabel,
          missingLabel = missingLabel,
          onValueCopied = onValueCopied,
        )
      }
    }
  }
}

@Composable
private fun ModuleStatusRow(
  label: String,
  available: Boolean,
  description: String,
  availableLabel: String,
  missingLabel: String,
  onValueCopied: ((String) -> Unit)?,
) {
  val statusText = if (available) availableLabel else missingLabel
  ReadableInfoRow(
    label = label,
    value = statusText,
    description = description,
    badge = statusText,
    badgeType = if (available) BadgeType.Good else BadgeType.Neutral,
    onCopied = onValueCopied,
  )
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun DevicesScreenPreview() {
  GearSenseTheme(dynamicColor = false) {
    DevicesScreenContent(
      info = DevicesInfo(
        gpu = GpuInfo(
          renderer = "Mali-G715 MC7",
          vendor = "ARM",
          openGlEsVersion = "OpenGL ES 3.2 v1.r47p0",
          vulkanSupported = true,
          vulkanVersionLabel = "Vulkan 1.3",
          vulkanHardwareLevel = 1,
        ),
        cameras = listOf(
          CameraLensInfo(
            cameraId = "0",
            facing = CameraFacing.Back,
            megapixelsFormatted = "50,3 MP",
            resolutionFormatted = "8192 × 6144 px",
            aperturesFormatted = "f/1,7",
            focalLengthsFormatted = "6,90 mm",
            camera2LevelLabel = "Level 3 (pełna kontrola + RAW/YUV)",
            camera2LevelTier = Camera2LevelTier.High,
          ),
          CameraLensInfo(
            cameraId = "1",
            facing = CameraFacing.Front,
            megapixelsFormatted = "10,5 MP",
            resolutionFormatted = "3840 × 2736 px",
            aperturesFormatted = "f/2,2",
            focalLengthsFormatted = "2,74 mm",
            camera2LevelLabel = "Pełne (kontrola manualna)",
            camera2LevelTier = Camera2LevelTier.High,
          ),
        ),
        modules = HardwareModulesInfo(
          hasNfc = true,
          hasNfcHce = true,
          hasBluetoothLe = true,
          hasBiometrics = true,
          biometricTypes = listOf("Czytnik linii papilarnych", "Rozpoznawanie twarzy"),
          hasEsim = true,
          hasGps = true,
          hasUsbOtg = true,
        ),
      ),
    )
  }
}
