package com.gearsense.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.gearsense.app.data.CellularSnapshot
import com.gearsense.app.data.CellularTypeTier
import com.gearsense.app.data.NetworkInfo
import com.gearsense.app.data.NetworkRepository
import com.gearsense.app.data.WifiBand
import com.gearsense.app.data.WifiConnectionStatus
import com.gearsense.app.data.WifiSnapshot
import com.gearsense.app.data.WifiSsidState
import com.gearsense.app.ui.components.BadgeType
import com.gearsense.app.ui.components.MetricSectionCard
import com.gearsense.app.ui.components.ReadableInfoRow
import com.gearsense.app.ui.components.StatusBadge
import com.gearsense.app.ui.theme.GearSenseTheme
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn

class NetworkViewModel(
  private val repository: NetworkRepository,
) : ViewModel() {
  private val refreshTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

  val uiState: StateFlow<NetworkInfo> = merge(
    repository.observeNetworkInfo(),
    refreshTrigger.map { repository.readSnapshot() },
  ).stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000L),
    initialValue = repository.readSnapshot(),
  )

  fun refresh() {
    refreshTrigger.tryEmit(Unit)
  }

  companion object {
    fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        NetworkViewModel(NetworkRepository(context.applicationContext))
      }
    }
  }
}

@Composable
fun NetworkScreen(
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val context = LocalContext.current
  val viewModel: NetworkViewModel = viewModel(
    factory = NetworkViewModel.factory(context),
  )
  val networkInfo by viewModel.uiState.collectAsStateWithLifecycle()

  var locationDenied by rememberSaveable { mutableStateOf(false) }
  var phoneStateDenied by rememberSaveable { mutableStateOf(false) }

  val locationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
  ) { result ->
    val fineGranted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true
    locationDenied = !fineGranted
    viewModel.refresh()
  }

  val phoneStateLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    phoneStateDenied = !granted
    viewModel.refresh()
  }

  NetworkScreenContent(
    networkInfo = networkInfo,
    locationDenied = locationDenied,
    phoneStateDenied = phoneStateDenied,
    onRequestWifiSsidPermission = {
      locationPermissionLauncher.launch(
        arrayOf(
          Manifest.permission.ACCESS_FINE_LOCATION,
          Manifest.permission.ACCESS_COARSE_LOCATION,
        )
      )
    },
    onRequestCellularTypePermission = {
      phoneStateLauncher.launch(Manifest.permission.READ_PHONE_STATE)
    },
    modifier = modifier,
    onValueCopied = onValueCopied,
  )
}

@Composable
private fun NetworkScreenContent(
  networkInfo: NetworkInfo,
  locationDenied: Boolean,
  phoneStateDenied: Boolean,
  onRequestWifiSsidPermission: () -> Unit,
  onRequestCellularTypePermission: () -> Unit,
  modifier: Modifier = Modifier,
  onValueCopied: ((String) -> Unit)? = null,
) {
  val wifi = networkInfo.wifi
  val cellular = networkInfo.cellular

  val (wifiStatusLabel, wifiStatusBadgeType) = when (wifi.status) {
    WifiConnectionStatus.Connected -> stringResource(R.string.network_wifi_connected) to BadgeType.Good
    WifiConnectionStatus.Disconnected -> stringResource(R.string.network_wifi_disconnected) to BadgeType.Neutral
    WifiConnectionStatus.Disabled -> stringResource(R.string.network_wifi_disabled) to BadgeType.Neutral
  }

  val cellularTypeBadgeType = when (cellular.networkTypeTier) {
    CellularTypeTier.Fast -> BadgeType.Good
    CellularTypeTier.Moderate -> BadgeType.Neutral
    CellularTypeTier.Legacy -> BadgeType.Warning
    CellularTypeTier.Unknown -> BadgeType.Neutral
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
        .testTag("network_screen"),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      MetricSectionCard(
        title = stringResource(R.string.network_card_wifi),
        icon = Icons.Rounded.Wifi,
        headerBadge = {
          StatusBadge(
            text = wifiStatusLabel,
            type = wifiStatusBadgeType,
          )
        },
      ) {
        ReadableInfoRow(
          label = stringResource(R.string.network_label_wifi_status),
          value = wifiStatusLabel,
          badge = wifiStatusLabel,
          badgeType = wifiStatusBadgeType,
          onCopied = onValueCopied,
        )

        if (wifi.status == WifiConnectionStatus.Connected) {
          when (wifi.ssidState) {
            WifiSsidState.Visible -> {
              ReadableInfoRow(
                label = stringResource(R.string.network_label_wifi_ssid),
                value = wifi.ssid.orEmpty(),
                badge = "SSID",
                badgeType = BadgeType.Good,
                onCopied = onValueCopied,
              )
            }
            WifiSsidState.PermissionRequired -> {
              ReadableInfoRow(
                label = stringResource(R.string.network_label_wifi_ssid),
                value = if (locationDenied) {
                  stringResource(R.string.network_wifi_ssid_permission_denied)
                } else {
                  stringResource(R.string.network_wifi_ssid_permission_needed)
                },
                badgeType = BadgeType.Neutral,
                onCopied = onValueCopied,
              )
              FilledTonalButton(
                onClick = onRequestWifiSsidPermission,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 6.dp)
                  .heightIn(min = 48.dp)
                  .testTag("wifi_request_ssid_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.LocationOn,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.network_wifi_request_ssid_button))
              }
            }
            WifiSsidState.LocationServicesDisabled -> {
              ReadableInfoRow(
                label = stringResource(R.string.network_label_wifi_ssid),
                value = stringResource(R.string.network_wifi_ssid_location_off),
                badgeType = BadgeType.Warning,
                onCopied = onValueCopied,
              )
            }
            WifiSsidState.Unavailable -> Unit
          }

          ReadableInfoRow(
            label = stringResource(R.string.network_label_wifi_band),
            value = when {
              wifi.band != null && wifi.frequencyMhz != null ->
                "${wifi.band.label} (${wifi.frequencyMhz} MHz)"
              wifi.band != null -> wifi.band.label
              else -> stringResource(R.string.value_unavailable)
            },
            description = stringResource(R.string.network_desc_wifi_band),
            badge = wifi.band?.label,
            badgeType = if (wifi.band?.isFastBand == true) BadgeType.Good else BadgeType.Neutral,
            onCopied = onValueCopied,
          )

          ReadableInfoRow(
            label = stringResource(R.string.network_label_wifi_speed),
            value = wifi.linkSpeedMbps?.let { "$it Mbps" } ?: stringResource(R.string.value_unavailable),
            description = stringResource(R.string.network_desc_wifi_speed),
            onCopied = onValueCopied,
          )

          ReadableInfoRow(
            label = stringResource(R.string.network_label_wifi_ip),
            value = wifi.localIpAddress ?: stringResource(R.string.value_unavailable),
            description = stringResource(R.string.network_desc_wifi_ip),
            onCopied = onValueCopied,
          )
        }
      }

      MetricSectionCard(
        title = stringResource(R.string.network_card_cellular),
        icon = Icons.Rounded.CellTower,
        headerBadge = {
          StatusBadge(
            text = if (cellular.isCellularActive) {
              stringResource(R.string.network_badge_active)
            } else {
              stringResource(R.string.network_badge_inactive)
            },
            type = if (cellular.isCellularActive) BadgeType.Good else BadgeType.Neutral,
          )
        },
      ) {
        ReadableInfoRow(
          label = stringResource(R.string.network_label_carrier),
          value = cellular.operatorName ?: stringResource(R.string.network_carrier_none),
          onCopied = onValueCopied,
        )

        if (cellular.needsPhoneStatePermission) {
          ReadableInfoRow(
            label = stringResource(R.string.network_label_cell_type),
            value = stringResource(R.string.network_cell_permission_needed),
            description = if (phoneStateDenied) {
              stringResource(R.string.network_desc_cell_type)
            } else {
              stringResource(R.string.network_desc_cell_type)
            },
            onCopied = onValueCopied,
          )
          FilledTonalButton(
            onClick = onRequestCellularTypePermission,
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 6.dp)
              .heightIn(min = 48.dp)
              .testTag("cellular_request_type_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.SimCard,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stringResource(R.string.network_cell_request_type_button))
          }
        } else {
          ReadableInfoRow(
            label = stringResource(R.string.network_label_cell_type),
            value = cellular.networkTypeLabel ?: stringResource(R.string.value_unavailable),
            description = stringResource(R.string.network_desc_cell_type),
            badge = cellular.networkTypeLabel,
            badgeType = cellularTypeBadgeType,
            onCopied = onValueCopied,
          )
        }

        ReadableInfoRow(
          label = stringResource(R.string.network_label_roaming),
          value = if (cellular.isRoaming) {
            stringResource(R.string.network_roaming_active)
          } else {
            stringResource(R.string.network_roaming_inactive)
          },
          badge = if (cellular.isRoaming) {
            stringResource(R.string.network_badge_roaming)
          } else {
            stringResource(R.string.network_badge_home)
          },
          badgeType = if (cellular.isRoaming) BadgeType.Warning else BadgeType.Good,
          onCopied = onValueCopied,
        )
      }
    }
  }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun NetworkScreenPreview() {
  GearSenseTheme(dynamicColor = false) {
    NetworkScreenContent(
      networkInfo = NetworkInfo(
        wifi = WifiSnapshot(
          status = WifiConnectionStatus.Connected,
          ssidState = WifiSsidState.PermissionRequired,
          ssid = null,
          band = WifiBand.Band5GHz,
          frequencyMhz = 5180,
          linkSpeedMbps = 866,
          localIpAddress = "192.168.1.42",
        ),
        cellular = CellularSnapshot(
          isCellularActive = false,
          operatorName = "Orange PL",
          networkTypeLabel = "5G (NR)",
          networkTypeTier = CellularTypeTier.Fast,
          needsPhoneStatePermission = false,
          isRoaming = false,
        ),
      ),
      locationDenied = false,
      phoneStateDenied = false,
      onRequestWifiSsidPermission = {},
      onRequestCellularTypePermission = {},
    )
  }
}
