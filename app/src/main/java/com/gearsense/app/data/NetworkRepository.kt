package com.gearsense.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import java.net.Inet4Address
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn

enum class WifiConnectionStatus {
  Connected,
  Disconnected,
  Disabled,
}

enum class WifiSsidState {
  Visible,
  PermissionRequired,
  LocationServicesDisabled,
  Unavailable,
}

enum class WifiBand(val label: String, val isFastBand: Boolean) {
  Band24GHz("2,4 GHz", false),
  Band5GHz("5 GHz", true),
  Band6GHz("6 GHz", true),
  Band60GHz("60 GHz", true),
}

enum class CellularTypeTier {
  Fast,
  Moderate,
  Legacy,
  Unknown,
}

data class WifiSnapshot(
  val status: WifiConnectionStatus,
  val ssidState: WifiSsidState,
  val ssid: String?,
  val band: WifiBand?,
  val frequencyMhz: Int?,
  val linkSpeedMbps: Int?,
  val localIpAddress: String?,
)

data class CellularSnapshot(
  val isCellularActive: Boolean,
  val operatorName: String?,
  val networkTypeLabel: String?,
  val networkTypeTier: CellularTypeTier,
  val needsPhoneStatePermission: Boolean,
  val isRoaming: Boolean,
)

data class NetworkInfo(
  val wifi: WifiSnapshot,
  val cellular: CellularSnapshot,
)

class NetworkRepository(
  private val context: Context,
) {
  fun readSnapshot(): NetworkInfo {
    val connectivityManager = context.getSystemService(ConnectivityManager::class.java)
    val activeNetwork = connectivityManager?.activeNetwork
    val activeCapabilities = activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }
    val activeLinkProperties = activeNetwork?.let { connectivityManager.getLinkProperties(it) }
    return buildNetworkInfo(
      activeCapabilities = activeCapabilities,
      activeLinkProperties = activeLinkProperties,
    )
  }

  fun observeNetworkInfo(): Flow<NetworkInfo> = callbackFlow {
    val connectivityManager = context.getSystemService(ConnectivityManager::class.java)
    trySend(readSnapshot())

    if (connectivityManager == null) {
      awaitClose {}
      return@callbackFlow
    }

    val callback = object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        trySend(readSnapshot())
      }

      override fun onLost(network: Network) {
        trySend(readSnapshot())
      }

      override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
        val linkProperties = connectivityManager.getLinkProperties(network)
        trySend(
          buildNetworkInfo(
            activeCapabilities = networkCapabilities,
            activeLinkProperties = linkProperties,
          )
        )
      }

      override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
        val capabilities = connectivityManager.getNetworkCapabilities(network)
        trySend(
          buildNetworkInfo(
            activeCapabilities = capabilities,
            activeLinkProperties = linkProperties,
          )
        )
      }
    }

    val registered = runCatching {
      connectivityManager.registerDefaultNetworkCallback(callback)
      true
    }.getOrDefault(false)

    awaitClose {
      if (registered) {
        runCatching { connectivityManager.unregisterNetworkCallback(callback) }
      }
    }
  }.flowOn(Dispatchers.IO)

  private fun buildNetworkInfo(
    activeCapabilities: NetworkCapabilities?,
    activeLinkProperties: LinkProperties?,
  ): NetworkInfo {
    val isWifiActive = activeCapabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    val isCellularActive = activeCapabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true

    return NetworkInfo(
      wifi = readWifiSnapshot(
        isWifiActive = isWifiActive,
        capabilities = activeCapabilities,
        linkProperties = activeLinkProperties,
      ),
      cellular = readCellularSnapshot(isCellularActive = isCellularActive),
    )
  }

  private fun readWifiSnapshot(
    isWifiActive: Boolean,
    capabilities: NetworkCapabilities?,
    linkProperties: LinkProperties?,
  ): WifiSnapshot {
    val wifiManager = context.applicationContext.getSystemService(WifiManager::class.java)
    val isWifiEnabled = runCatching { wifiManager?.isWifiEnabled == true }.getOrDefault(isWifiActive)

    val status = when {
      isWifiActive -> WifiConnectionStatus.Connected
      isWifiEnabled -> WifiConnectionStatus.Disconnected
      else -> WifiConnectionStatus.Disabled
    }

    if (status != WifiConnectionStatus.Connected) {
      return WifiSnapshot(
        status = status,
        ssidState = WifiSsidState.Unavailable,
        ssid = null,
        band = null,
        frequencyMhz = null,
        linkSpeedMbps = null,
        localIpAddress = null,
      )
    }

    val wifiInfo = extractWifiInfo(capabilities, wifiManager)
    val hasFineLocation = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED

    val rawSsid = runCatching { wifiInfo?.ssid }.getOrNull()?.trim()
    val cleanSsid = rawSsid
      ?.removePrefix("\"")
      ?.removeSuffix("\"")
      ?.takeIf {
        it.isNotBlank() &&
          !it.equals("<unknown ssid>", ignoreCase = true) &&
          !it.equals("0x", ignoreCase = true)
      }

    val (ssidState, ssidValue) = when {
      cleanSsid != null -> WifiSsidState.Visible to cleanSsid
      !hasFineLocation -> WifiSsidState.PermissionRequired to null
      else -> WifiSsidState.LocationServicesDisabled to null
    }

    val freqMhz = runCatching { wifiInfo?.frequency }.getOrNull()?.takeIf { it > 0 }
    val band = freqMhz?.let(::mapFrequencyToBand)

    val linkSpeedFromWifi = runCatching { wifiInfo?.linkSpeed }.getOrNull()?.takeIf { it > 0 }
    val fallbackDownstreamMbps = capabilities?.linkDownstreamBandwidthKbps
      ?.takeIf { it > 0 }
      ?.let { it / 1_000 }
    val linkSpeedMbps = linkSpeedFromWifi ?: fallbackDownstreamMbps

    val localIp = extractLocalIpAddress(linkProperties)

    return WifiSnapshot(
      status = status,
      ssidState = ssidState,
      ssid = ssidValue,
      band = band,
      frequencyMhz = freqMhz,
      linkSpeedMbps = linkSpeedMbps,
      localIpAddress = localIp,
    )
  }

  private fun extractWifiInfo(
    capabilities: NetworkCapabilities?,
    wifiManager: WifiManager?,
  ): WifiInfo? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val transportWifi = capabilities?.transportInfo as? WifiInfo
      if (transportWifi != null) return transportWifi
    }

    return runCatching {
      @Suppress("DEPRECATION")
      wifiManager?.connectionInfo
    }.getOrNull()
  }

  private fun extractLocalIpAddress(linkProperties: LinkProperties?): String? {
    val addresses = linkProperties?.linkAddresses.orEmpty().mapNotNull { it.address }
    val ipv4 = addresses.firstOrNull { !it.isLoopbackAddress && it is Inet4Address }?.hostAddress
    if (!ipv4.isNullOrBlank()) return ipv4

    val ipv6 = addresses.firstOrNull { !it.isLoopbackAddress }?.hostAddress
    return ipv6?.substringBefore('%')
  }

  private fun mapFrequencyToBand(frequencyMhz: Int): WifiBand? = when (frequencyMhz) {
    in 2400..2500 -> WifiBand.Band24GHz
    in 4900..5900 -> WifiBand.Band5GHz
    in 5925..7125 -> WifiBand.Band6GHz
    in 57000..71000 -> WifiBand.Band60GHz
    else -> null
  }

  private fun readCellularSnapshot(isCellularActive: Boolean): CellularSnapshot {
    val telephonyManager = context.getSystemService(TelephonyManager::class.java)
    if (telephonyManager == null) {
      return CellularSnapshot(
        isCellularActive = isCellularActive,
        operatorName = null,
        networkTypeLabel = null,
        networkTypeTier = CellularTypeTier.Unknown,
        needsPhoneStatePermission = false,
        isRoaming = false,
      )
    }

    val operatorName = runCatching {
      telephonyManager.networkOperatorName?.trim()?.takeIf { it.isNotEmpty() }
        ?: telephonyManager.simOperatorName?.trim()?.takeIf { it.isNotEmpty() }
    }.getOrNull()

    val isRoaming = runCatching { telephonyManager.isNetworkRoaming }.getOrDefault(false)

    val hasPhoneStatePermission = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.READ_PHONE_STATE,
    ) == PackageManager.PERMISSION_GRANTED

    val requiresPermissionOnThisApi = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    if (requiresPermissionOnThisApi && !hasPhoneStatePermission) {
      return CellularSnapshot(
        isCellularActive = isCellularActive,
        operatorName = operatorName,
        networkTypeLabel = null,
        networkTypeTier = CellularTypeTier.Unknown,
        needsPhoneStatePermission = true,
        isRoaming = isRoaming,
      )
    }

    val rawNetworkType = runCatching {
      @Suppress("MissingPermission")
      telephonyManager.dataNetworkType
    }.getOrDefault(TelephonyManager.NETWORK_TYPE_UNKNOWN)

    val (typeLabel, tier) = mapCellularNetworkType(rawNetworkType)

    return CellularSnapshot(
      isCellularActive = isCellularActive,
      operatorName = operatorName,
      networkTypeLabel = typeLabel,
      networkTypeTier = tier,
      needsPhoneStatePermission = false,
      isRoaming = isRoaming,
    )
  }

  private fun mapCellularNetworkType(type: Int): Pair<String?, CellularTypeTier> {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && type == TelephonyManager.NETWORK_TYPE_NR) {
      return "5G (NR)" to CellularTypeTier.Fast
    }

    return when (type) {
      TelephonyManager.NETWORK_TYPE_LTE -> "4G / LTE" to CellularTypeTier.Fast
      TelephonyManager.NETWORK_TYPE_HSPAP -> "3G (HSPA+)" to CellularTypeTier.Moderate
      TelephonyManager.NETWORK_TYPE_HSPA,
      TelephonyManager.NETWORK_TYPE_HSDPA,
      TelephonyManager.NETWORK_TYPE_HSUPA,
      -> "3G (HSPA)" to CellularTypeTier.Moderate
      TelephonyManager.NETWORK_TYPE_UMTS,
      TelephonyManager.NETWORK_TYPE_EVDO_0,
      TelephonyManager.NETWORK_TYPE_EVDO_A,
      TelephonyManager.NETWORK_TYPE_EVDO_B,
      TelephonyManager.NETWORK_TYPE_EHRPD,
      TelephonyManager.NETWORK_TYPE_TD_SCDMA,
      -> "3G (UMTS)" to CellularTypeTier.Moderate
      TelephonyManager.NETWORK_TYPE_EDGE -> "2G (EDGE)" to CellularTypeTier.Legacy
      TelephonyManager.NETWORK_TYPE_GPRS,
      TelephonyManager.NETWORK_TYPE_GSM,
      TelephonyManager.NETWORK_TYPE_CDMA,
      TelephonyManager.NETWORK_TYPE_1xRTT,
      TelephonyManager.NETWORK_TYPE_IDEN,
      -> "2G (GPRS / GSM)" to CellularTypeTier.Legacy
      else -> null to CellularTypeTier.Unknown
    }
  }
}
