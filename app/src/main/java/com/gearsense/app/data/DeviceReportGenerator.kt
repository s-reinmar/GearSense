package com.gearsense.app.data

import android.content.Context
import com.example.BuildConfig
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DeviceReportGenerator(
  private val context: Context,
) {
  private val polishLocale: Locale = Locale.forLanguageTag("pl-PL")

  suspend fun generateMarkdownReport(): String = withContext(Dispatchers.IO) {
    val appContext = context.applicationContext
    val timestamp = runCatching {
      LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", polishLocale))
    }.getOrDefault("")

    val systemInfo = runCatching { SystemRepository(appContext).readSnapshot() }.getOrNull()
    val cpuInfo = runCatching { CpuRepository().readSnapshot() }.getOrNull()
    val displayInfo = runCatching { DisplayRepository(appContext).readDisplayInfo() }.getOrNull()
    val networkInfo = runCatching { NetworkRepository(appContext).readSnapshot() }.getOrNull()
    val batteryInfo = runCatching { BatteryRepository(appContext).readSnapshot() }.getOrNull()
    val androidInfo = runCatching { AndroidSystemRepository(appContext).readAndroidSystemInfo() }.getOrNull()
    val devicesInfo = runCatching { DevicesRepository(appContext).readDevicesInfo() }.getOrNull()
    val thermalInfo = runCatching { ThermalRepository(appContext).readSnapshot() }.getOrNull()
    val sensorsState = runCatching { SensorsRepository(appContext).readStaticSnapshot() }.getOrNull()
    val appsList = runCatching { AppsRepository(appContext).loadInstalledApps() }.getOrNull()
    val codecsList = runCatching { CodecsRepository().loadCodecs() }.getOrNull()
    val storageInfo = runCatching { StorageRepository(appContext).readStorageInfo() }.getOrNull()
    val propsData = runCatching { SystemPropsRepository().loadSystemProperties() }.getOrNull()

    buildString {
      appendLine("# Raport diagnostyczny GearSense")
      if (timestamp.isNotBlank()) {
        appendLine("_Wygenerowano: $timestamp · GearSense ${BuildConfig.VERSION_NAME}_")
      }
      appendLine()

      appendLine("## 1. System")
      if (systemInfo != null) {
        appendLine("- **Model:** ${systemInfo.device.model}")
        appendLine("- **Producent:** ${systemInfo.device.manufacturer}")
        appendLine("- **Nazwa kodowa:** ${systemInfo.device.codename}")
        appendLine("- **Płyta główna:** ${systemInfo.device.board}")
        appendLine("- **Pamięć RAM:** ${systemInfo.ram.usedFormatted} / ${systemInfo.ram.totalFormatted} (${systemInfo.ram.usagePercent}%, wolne: ${systemInfo.ram.availableFormatted})")
        appendLine("- **Uptime:** ${systemInfo.uptimeFormatted}")
      } else {
        appendLine("- $RESTRICTED_MESSAGE")
      }
      appendLine()

      appendLine("## 2. Procesor")
      if (cpuInfo != null) {
        appendLine("- **Architektura:** ${cpuInfo.architectureLabel}")
        appendLine("- **Wspierane ABI:** ${cpuInfo.supportedAbis.joinToString(", ")}")
        appendLine("- **Rdzenie fizyczne:** ${cpuInfo.physicalCoreCount} (${cpuInfo.coreTopologyLabel})")
        appendLine("- **Układ / SoC:** ${cpuInfo.socName}")
        val freqSummary = if (cpuInfo.isSysfsFreqReadable) {
          cpuInfo.cores.joinToString(", ") { c ->
            "CPU${c.index}: ${c.currentFreqFormatted ?: "uśpiony"}"
          }
        } else {
          RESTRICTED_MESSAGE
        }
        appendLine("- **Taktowanie rdzeni:** $freqSummary")
      } else {
        appendLine("- $RESTRICTED_MESSAGE")
      }
      appendLine()

      appendLine("## 3. Wyświetlacz")
      if (displayInfo != null) {
        appendLine("- **Rozdzielczość:** ${displayInfo.resolutionFormatted} (${displayInfo.aspectRatioLabel})")
        appendLine("- **Przekątna:** ${displayInfo.diagonalInchesFormatted}")
        appendLine("- **Zagęszczenie:** ${displayInfo.densityDpi} dpi (${displayInfo.densityBucket}, ~${displayInfo.actualPpi} PPI)")
        appendLine("- **Odświeżanie:** ${displayInfo.currentRefreshRateFormatted}")
        appendLine("- **HDR10:** ${yesNo(displayInfo.supportsHdr10)} · **Dolby Vision:** ${yesNo(displayInfo.supportsDolbyVision)}")
        appendLine("- **Szeroka paleta barw:** ${yesNo(displayInfo.supportsWideColorGamut)}")
      } else {
        appendLine("- $RESTRICTED_MESSAGE")
      }
      appendLine()

      appendLine("## 4. Sieć")
      if (networkInfo != null) {
        val wifiStatus = when (networkInfo.wifi.status) {
          WifiConnectionStatus.Connected -> "Połączono"
          WifiConnectionStatus.Disconnected -> "Rozłączono"
          WifiConnectionStatus.Disabled -> "Wyłączone"
        }
        appendLine("- **Wi-Fi:** $wifiStatus")
        if (networkInfo.wifi.status == WifiConnectionStatus.Connected) {
          appendLine("- **Pasmo / Prędkość:** ${networkInfo.wifi.band?.label ?: "—"} · ${networkInfo.wifi.linkSpeedMbps?.let { "$it Mbps" } ?: "—"}")
          appendLine("- **Lokalny IP:** ${networkInfo.wifi.localIpAddress ?: RESTRICTED_MESSAGE}")
        }
        appendLine("- **Operator komórkowy:** ${networkInfo.cellular.operatorName ?: "Brak sieci"}")
        appendLine("- **Typ sieci komórkowej:** ${networkInfo.cellular.networkTypeLabel ?: RESTRICTED_MESSAGE}")
        appendLine("- **Roaming:** ${yesNo(networkInfo.cellular.isRoaming)}")
      } else {
        appendLine("- $RESTRICTED_MESSAGE")
      }
      appendLine()

      appendLine("## 5. Bateria")
      if (batteryInfo != null) {
        appendLine("- **Poziom:** ${batteryInfo.levelPercent}%")
        appendLine("- **Status:** ${batteryStatusLabel(batteryInfo.chargeStatus)}")
        appendLine("- **Źródło zasilania:** ${batterySourceLabel(batteryInfo.powerSource)}")
        appendLine("- **Kondycja:** ${batteryHealthLabel(batteryInfo.health)}")
        appendLine("- **Technologia:** ${batteryInfo.technology ?: "Nieznana"}")
        appendLine("- **Temperatura:** ${batteryInfo.temperatureFormatted ?: "—"}")
        appendLine("- **Napięcie:** ${batteryInfo.voltageFormatted ?: "—"}")
        appendLine("- **Bieżący prąd:** ${batteryInfo.currentFormatted ?: RESTRICTED_MESSAGE}")
      } else {
        appendLine("- $RESTRICTED_MESSAGE")
      }
      appendLine()

      appendLine("## 6. Android")
      if (androidInfo != null) {
        appendLine("- **Wersja:** ${androidInfo.androidVersionDisplay} (API ${androidInfo.apiLevel})")
        appendLine("- **Poprawka bezpieczeństwa:** ${androidInfo.securityPatchFormatted ?: "—"}")
        appendLine("- **Project Treble:** ${yesNo(androidInfo.trebleSupported)} · **Seamless A/B:** ${yesNo(androidInfo.abSeamlessSupported)}")
        appendLine("- **Google Play Services:** ${androidInfo.playServicesVersionShort ?: "Nie zainstalowano"}")
        appendLine("- **Strefa czasowa / Język:** ${androidInfo.timeZoneDisplay} · ${androidInfo.languageDisplay}")
        appendLine("- **Opcje programistyczne:** ${yesNo(androidInfo.developerOptionsEnabled)} · **Debugowanie USB:** ${yesNo(androidInfo.usbDebuggingEnabled)}")
      } else {
        appendLine("- $RESTRICTED_MESSAGE")
      }
      appendLine()

      appendLine("## 7. Urządzenia")
      if (devicesInfo != null) {
        appendLine("- **GPU:** ${devicesInfo.gpu.renderer ?: RESTRICTED_MESSAGE} (${devicesInfo.gpu.vendor ?: "—"})")
        appendLine("- **OpenGL ES:** ${devicesInfo.gpu.openGlEsVersion} · **Vulkan:** ${devicesInfo.gpu.vulkanVersionLabel ?: "Brak"}")
        appendLine("- **Aparaty:** ${devicesInfo.cameras.size} wykrytych obiektywów")
        devicesInfo.cameras.forEach { cam ->
          val side = when (cam.facing) {
            CameraFacing.Back -> "Tył"
            CameraFacing.Front -> "Przód"
            CameraFacing.External -> "Zewnętrzny"
          }
          appendLine("  - ID ${cam.cameraId} ($side): ${cam.megapixelsFormatted}, ${cam.aperturesFormatted}, ${cam.focalLengthsFormatted}, ${cam.camera2LevelLabel}")
        }
        val m = devicesInfo.modules
        appendLine("- **Moduły:** NFC=${yesNo(m.hasNfc)}, BLE=${yesNo(m.hasBluetoothLe)}, Biometria=${yesNo(m.hasBiometrics)}, eSIM=${yesNo(m.hasEsim)}, GPS=${yesNo(m.hasGps)}, USB OTG=${yesNo(m.hasUsbOtg)}")
      } else {
        appendLine("- $RESTRICTED_MESSAGE")
      }
      appendLine()

      appendLine("## 8. Termika")
      if (thermalInfo != null) {
        appendLine("- **Status termiczny:** ${thermalLevelLabel(thermalInfo.systemLevel)}")
        if (thermalInfo.zones.isNotEmpty()) {
          thermalInfo.zones.forEach { z ->
            appendLine("  - ${z.displayName} (${z.technicalName}): ${z.temperatureFormatted}")
          }
        } else {
          appendLine("- **Strefy termiczne:** $RESTRICTED_MESSAGE")
        }
      } else {
        appendLine("- $RESTRICTED_MESSAGE")
      }
      appendLine()

      appendLine("## 9. Czujniki")
      if (sensorsState != null) {
        appendLine("- **Łączna liczba czujników:** ${sensorsState.totalCount}")
        sensorsState.groupedSensors.forEach { (cat, list) ->
          val catName = when (cat) {
            SensorCategory.Motion -> "Ruch"
            SensorCategory.Position -> "Pozycja"
            SensorCategory.Environment -> "Środowisko"
          }
          appendLine("- **$catName:** ${list.size}")
        }
      } else {
        appendLine("- $RESTRICTED_MESSAGE")
      }
      appendLine()

      appendLine("## 10. Aplikacje")
      if (appsList != null) {
        val userApps = appsList.count { !it.isSystemApp }
        val sysApps = appsList.size - userApps
        val legacyCount = appsList.count { it.isLegacyTargetSdk }
        appendLine("- **Łącznie:** ${appsList.size} (użytkownika: $userApps, systemowe: $sysApps)")
        appendLine("- **Aplikacje ze starszym Target SDK (< 30):** $legacyCount")
      } else {
        appendLine("- $RESTRICTED_MESSAGE")
      }
      appendLine()

      appendLine("## 11. Kodeki")
      if (codecsList != null) {
        val hw = codecsList.count { it.isHardwareAccelerated }
        val sw = codecsList.size - hw
        val videoFormats = codecsList
          .filter { it.mediaType == CodecMediaType.Video && it.direction == CodecDirection.Decoder }
          .map { it.readableFormat }
          .distinct()
          .joinToString(", ")
        appendLine("- **Łącznie wpisów:** ${codecsList.size} (HW: $hw, SW: $sw)")
        if (videoFormats.isNotEmpty()) {
          appendLine("- **Dekodery wideo:** $videoFormats")
        }
      } else {
        appendLine("- $RESTRICTED_MESSAGE")
      }
      appendLine()

      appendLine("## 12. Katalogi i pamięć")
      if (storageInfo != null) {
        val internal = storageInfo.internalStorage
        if (internal.isAccessible) {
          appendLine("- **Pamięć wewnętrzna:** zajęte ${internal.usedFormatted} / ${internal.totalFormatted} (${internal.usagePercent}%, wolne: ${internal.freeFormatted})")
        } else {
          appendLine("- **Pamięć wewnętrzna:** $RESTRICTED_MESSAGE")
        }
        storageInfo.sdCardStorage?.let { sd ->
          appendLine("- **Karta SD:** zajęte ${sd.usedFormatted} / ${sd.totalFormatted} (${sd.usagePercent}%, wolne: ${sd.freeFormatted})")
        }
        val sysPart = storageInfo.systemPartition
        if (sysPart.isAccessible) {
          appendLine("- **Partycja systemowa:** zajęte ${sysPart.usedFormatted} / ${sysPart.totalFormatted} (${sysPart.usagePercent}%)")
        } else {
          appendLine("- **Partycja systemowa:** $RESTRICTED_MESSAGE")
        }
      } else {
        appendLine("- $RESTRICTED_MESSAGE")
      }
      appendLine()

      appendLine("## 13. Pliki systemowe")
      if (propsData != null) {
        appendLine("- **Odczytane właściwości:** ${propsData.entries.size}")
        if (propsData.isGetPropRestricted) {
          appendLine("- **getprop:** $RESTRICTED_MESSAGE")
        }
      } else {
        appendLine("- $RESTRICTED_MESSAGE")
      }
      appendLine()
      appendLine("---")
      appendLine("Wygenerowano lokalnie w **GearSense** (Zero reklam / Zero trackerów).")
    }
  }

  private fun yesNo(flag: Boolean): String = if (flag) "Tak" else "Nie"

  private fun batteryStatusLabel(status: BatteryChargeStatus): String = when (status) {
    BatteryChargeStatus.Charging -> "Ładowanie"
    BatteryChargeStatus.Discharging -> "Rozładowywanie"
    BatteryChargeStatus.Full -> "Pełna"
    BatteryChargeStatus.NotCharging -> "Nie ładuje się"
    BatteryChargeStatus.Unknown -> "Nieznany"
  }

  private fun batterySourceLabel(source: BatteryPowerSource): String = when (source) {
    BatteryPowerSource.Ac -> "Ładowarka sieciowa (AC)"
    BatteryPowerSource.Usb -> "Port USB"
    BatteryPowerSource.Wireless -> "Bezprzewodowe"
    BatteryPowerSource.Dock -> "Stacja dokująca"
    BatteryPowerSource.Battery -> "Bateria"
  }

  private fun batteryHealthLabel(health: BatteryHealthStatus): String = when (health) {
    BatteryHealthStatus.Good -> "Dobra"
    BatteryHealthStatus.Overheat -> "Przegrzanie"
    BatteryHealthStatus.Dead -> "Uszkodzona"
    BatteryHealthStatus.OverVoltage -> "Zbyt wysokie napięcie"
    BatteryHealthStatus.Cold -> "Zbyt niska temperatura"
    BatteryHealthStatus.Failure -> "Błąd ogniwa"
    BatteryHealthStatus.Unknown -> "Nieznana"
  }

  private fun thermalLevelLabel(level: SystemThermalLevel): String = when (level) {
    SystemThermalLevel.Optimal -> "Optymalna"
    SystemThermalLevel.Light -> "Lekkie nagrzanie"
    SystemThermalLevel.Moderate -> "Umiarkowane nagrzanie"
    SystemThermalLevel.Severe -> "Throttling"
    SystemThermalLevel.Critical -> "Krytyczna temperatura"
    SystemThermalLevel.Emergency -> "Stan alarmowy"
    SystemThermalLevel.Shutdown -> "Ryzyko wyłączenia"
    SystemThermalLevel.UnsupportedApi -> "Wymaga Androida 10+"
  }

  private companion object {
    const val RESTRICTED_MESSAGE = "Ograniczone przez system Android"
  }
}
