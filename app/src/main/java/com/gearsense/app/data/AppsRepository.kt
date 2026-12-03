package com.gearsense.app.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.graphics.drawable.toBitmap
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class InstalledAppInfo(
  val packageName: String,
  val appName: String,
  val versionFormatted: String,
  val targetSdk: Int,
  val isLegacyTargetSdk: Boolean,
  val lastUpdateFormatted: String,
  val isSystemApp: Boolean,
)

class AppsRepository(
  private val context: Context,
) {
  private val polishLocale: Locale = Locale.forLanguageTag("pl-PL")
  private val dateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy", polishLocale)

  private val iconCache = LruCache<String, ImageBitmap>(120)

  fun loadInstalledApps(): List<InstalledAppInfo> {
    val pm = context.packageManager
    val packages = runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0L))
      } else {
        @Suppress("DEPRECATION")
        pm.getInstalledPackages(0)
      }
    }.getOrDefault(emptyList())

    return packages.mapNotNull { pkgInfo ->
      val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
      val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
      val label = runCatching { appInfo.loadLabel(pm).toString().trim() }
        .getOrDefault("")
        .ifBlank { pkgInfo.packageName }

      val versionName = pkgInfo.versionName?.trim()?.takeIf { it.isNotEmpty() } ?: "—"
      val versionCode = PackageInfoCompat.getLongVersionCode(pkgInfo)
      val targetSdk = appInfo.targetSdkVersion
      val updatedDate = formatTimestamp(pkgInfo.lastUpdateTime)

      InstalledAppInfo(
        packageName = pkgInfo.packageName,
        appName = label,
        versionFormatted = "$versionName ($versionCode)",
        targetSdk = targetSdk,
        isLegacyTargetSdk = targetSdk < 30,
        lastUpdateFormatted = updatedDate,
        isSystemApp = isSystem,
      )
    }.sortedBy { it.appName.lowercase(polishLocale) }
  }

  fun loadAppIcon(packageName: String): ImageBitmap? {
    iconCache.get(packageName)?.let { return it }

    val loaded = runCatching {
      val drawable = context.packageManager.getApplicationIcon(packageName)
      drawable.toBitmap(width = ICON_SIZE_PX, height = ICON_SIZE_PX).asImageBitmap()
    }.getOrNull()

    if (loaded != null) {
      iconCache.put(packageName, loaded)
    }
    return loaded
  }

  private fun formatTimestamp(epochMillis: Long): String {
    if (epochMillis <= 0L) return "Nieznana"
    return runCatching {
      Instant.ofEpochMilli(epochMillis)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
        .format(dateFormatter)
    }.getOrDefault("Nieznana")
  }

  private companion object {
    const val ICON_SIZE_PX = 96
  }
}
