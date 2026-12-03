package com.gearsense.app.data

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.Build
import android.provider.Settings
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone

enum class EncryptionState {
  ActiveFbe,
  ActiveFde,
  Active,
  Inactive,
  Unsupported,
}

data class AndroidSystemInfo(
  val androidVersionDisplay: String,
  val androidReleaseRaw: String,
  val apiLevel: Int,
  val securityPatchRaw: String?,
  val securityPatchFormatted: String?,
  val trebleSupported: Boolean,
  val abSeamlessSupported: Boolean,
  val activeAbSlot: String?,
  val playServicesVersionShort: String?,
  val playServicesVersionFull: String?,
  val encryptionState: EncryptionState,
  val timeZoneDisplay: String,
  val timeZoneOffsetBadge: String,
  val languageDisplay: String,
  val languageTagBadge: String,
  val developerOptionsEnabled: Boolean,
  val usbDebuggingEnabled: Boolean,
)

class AndroidSystemRepository(
  private val context: Context,
) {
  private val polishLocale: Locale = Locale.forLanguageTag("pl-PL")

  fun readAndroidSystemInfo(): AndroidSystemInfo {
    val apiLevel = Build.VERSION.SDK_INT
    val release = Build.VERSION.RELEASE.orEmpty().trim().ifBlank { apiLevel.toString() }
    val codename = mapApiToAndroidCodename(apiLevel)
    val versionDisplay = if (codename != null) {
      "Android $release ($codename)"
    } else {
      "Android $release"
    }

    val rawPatch = Build.VERSION.SECURITY_PATCH.orEmpty().trim().takeIf { it.isNotEmpty() }
    val formattedPatch = rawPatch?.let(::formatSecurityPatchDate)

    val trebleProp = readSystemPropertySafely("ro.treble.enabled")
    val vndkProp = readSystemPropertySafely("ro.vndk.version")
    val trebleSupported = trebleProp.equals("true", ignoreCase = true) ||
      !vndkProp.isNullOrBlank()

    val abProp = readSystemPropertySafely("ro.build.ab_update")
    val slotSuffix = readSystemPropertySafely("ro.boot.slot_suffix")
      ?.trim()
      ?.takeIf { it.isNotEmpty() }
    val abSeamlessSupported = abProp.equals("true", ignoreCase = true) || slotSuffix != null
    val activeSlot = slotSuffix?.removePrefix("_")?.uppercase(Locale.ROOT)

    val (gmsShort, gmsFull) = readPlayServicesVersionSafely()
    val encryptionState = detectEncryptionState()

    val tz = TimeZone.getDefault()
    val offsetMillis = tz.getOffset(System.currentTimeMillis())
    val offsetBadge = formatUtcOffset(offsetMillis)
    val timeZoneDisplay = "${tz.id} (${tz.getDisplayName(false, TimeZone.SHORT, polishLocale)})"

    val defaultLocale = Locale.getDefault()
    val languageName = defaultLocale.getDisplayLanguage(polishLocale)
      .replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(polishLocale) else ch.toString() }
    val countryName = defaultLocale.getDisplayCountry(polishLocale)
    val languageDisplay = if (countryName.isNotBlank()) {
      "$languageName ($countryName)"
    } else {
      languageName.ifBlank { defaultLocale.toLanguageTag() }
    }
    val languageTagBadge = defaultLocale.toLanguageTag()

    val developerOptionsEnabled = readGlobalSettingFlagSafely(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED)
    val usbDebuggingEnabled = readGlobalSettingFlagSafely(Settings.Global.ADB_ENABLED)

    return AndroidSystemInfo(
      androidVersionDisplay = versionDisplay,
      androidReleaseRaw = release,
      apiLevel = apiLevel,
      securityPatchRaw = rawPatch,
      securityPatchFormatted = formattedPatch,
      trebleSupported = trebleSupported,
      abSeamlessSupported = abSeamlessSupported,
      activeAbSlot = activeSlot,
      playServicesVersionShort = gmsShort,
      playServicesVersionFull = gmsFull,
      encryptionState = encryptionState,
      timeZoneDisplay = timeZoneDisplay,
      timeZoneOffsetBadge = offsetBadge,
      languageDisplay = languageDisplay,
      languageTagBadge = languageTagBadge,
      developerOptionsEnabled = developerOptionsEnabled,
      usbDebuggingEnabled = usbDebuggingEnabled,
    )
  }

  private fun readPlayServicesVersionSafely(): Pair<String?, String?> {
    return runCatching {
      val packageInfo = context.packageManager.getPackageInfo("com.google.android.gms", 0)
      val full = packageInfo.versionName?.trim()?.takeIf { it.isNotEmpty() } ?: return null to null
      val shortVersion = full.substringBefore(' ').trim().ifBlank { full }
      shortVersion to full
    }.getOrDefault(null to null)
  }

  private fun detectEncryptionState(): EncryptionState {
    val dpmStatus = runCatching {
      context.getSystemService(DevicePolicyManager::class.java)?.storageEncryptionStatus
    }.getOrNull()

    val cryptoType = readSystemPropertySafely("ro.crypto.type")?.lowercase(Locale.ROOT)
    val cryptoState = readSystemPropertySafely("ro.crypto.state")?.lowercase(Locale.ROOT)

    val isEncrypted = dpmStatus == DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE ||
      dpmStatus == DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_PER_USER ||
      dpmStatus == DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_DEFAULT_KEY ||
      cryptoState == "encrypted"

    return when {
      isEncrypted && cryptoType == "file" -> EncryptionState.ActiveFbe
      isEncrypted && cryptoType == "block" -> EncryptionState.ActiveFde
      isEncrypted -> EncryptionState.Active
      dpmStatus == DevicePolicyManager.ENCRYPTION_STATUS_UNSUPPORTED -> EncryptionState.Unsupported
      else -> EncryptionState.Inactive
    }
  }

  private fun readGlobalSettingFlagSafely(settingKey: String): Boolean {
    return runCatching {
      Settings.Global.getInt(context.contentResolver, settingKey, 0) == 1
    }.getOrDefault(false)
  }

  private fun readSystemPropertySafely(key: String): String? {
    return runCatching {
      val systemPropertiesClass = Class.forName("android.os.SystemProperties")
      val getMethod = systemPropertiesClass.getMethod("get", String::class.java, String::class.java)
      (getMethod.invoke(null, key, "") as? String)?.trim()?.takeIf { it.isNotEmpty() }
    }.getOrNull()
  }

  private fun formatSecurityPatchDate(isoDate: String): String {
    return runCatching {
      val date = LocalDate.parse(isoDate, DateTimeFormatter.ISO_LOCAL_DATE)
      val formatter = DateTimeFormatter.ofPattern("d MMMM yyyy", polishLocale)
      date.format(formatter)
    }.getOrDefault(isoDate)
  }

  private fun formatUtcOffset(offsetMillis: Int): String {
    val totalMinutes = offsetMillis / 60_000
    val sign = if (totalMinutes >= 0) "+" else "-"
    val absMinutes = kotlin.math.abs(totalMinutes)
    val hours = absMinutes / 60
    val minutes = absMinutes % 60
    return if (minutes == 0) {
      "UTC$sign$hours"
    } else {
      String.format(Locale.ROOT, "UTC%s%d:%02d", sign, hours, minutes)
    }
  }

  private fun mapApiToAndroidCodename(api: Int): String? = when (api) {
    26 -> "Oreo"
    27 -> "Oreo"
    28 -> "Pie"
    29 -> "Android 10"
    30 -> "Android 11"
    31 -> "Android 12"
    32 -> "Android 12L"
    33 -> "Tiramisu"
    34 -> "Upside Down Cake"
    35 -> "Vanilla Ice Cream"
    36 -> "Baklava"
    else -> null
  }
}
