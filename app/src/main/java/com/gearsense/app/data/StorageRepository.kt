package com.gearsense.app.data

import android.content.Context
import android.os.Environment
import android.os.StatFs
import java.io.File
import java.util.Locale

enum class StorageUsageStatus {
  Optimal,
  High,
  LowSpace,
}

data class StoragePartitionInfo(
  val id: String,
  val path: String,
  val isAccessible: Boolean,
  val totalBytes: Long,
  val freeBytes: Long,
  val usedBytes: Long,
  val usageFraction: Float,
  val usagePercent: Int,
  val totalFormatted: String,
  val usedFormatted: String,
  val freeFormatted: String,
  val status: StorageUsageStatus,
)

data class SystemPathEntry(
  val friendlyName: String,
  val path: String,
  val description: String,
)

data class StorageInfo(
  val internalStorage: StoragePartitionInfo,
  val sdCardStorage: StoragePartitionInfo?,
  val systemPartition: StoragePartitionInfo,
  val systemPaths: List<SystemPathEntry>,
)

class StorageRepository(
  private val context: Context,
) {
  private val polishLocale: Locale = Locale.forLanguageTag("pl-PL")

  fun readStorageInfo(): StorageInfo {
    val dataDir = Environment.getDataDirectory()
    val internal = readPartitionSafely(id = "internal", path = dataDir.absolutePath)

    val sdRootDir = findRemovableSdCardDir()
    val sdCard = sdRootDir?.let { dir ->
      readPartitionSafely(id = "sd_card", path = dir.absolutePath)
        .takeIf { it.isAccessible && it.totalBytes > 0L }
    }

    val rootDir = Environment.getRootDirectory()
    val systemPartition = readPartitionSafely(id = "system", path = rootDir.absolutePath)

    val paths = collectSystemPaths(sdRootDir)

    return StorageInfo(
      internalStorage = internal,
      sdCardStorage = sdCard,
      systemPartition = systemPartition,
      systemPaths = paths,
    )
  }

  private fun readPartitionSafely(id: String, path: String): StoragePartitionInfo {
    return runCatching {
      val stat = StatFs(path)
      val total = stat.totalBytes.coerceAtLeast(0L)
      val free = stat.availableBytes.coerceIn(0L, total)
      val used = (total - free).coerceAtLeast(0L)
      val fraction = if (total > 0L) (used.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
      val percent = (fraction * 100f).toInt().coerceIn(0, 100)
      val status = when {
        percent >= 90 -> StorageUsageStatus.LowSpace
        percent >= 75 -> StorageUsageStatus.High
        else -> StorageUsageStatus.Optimal
      }

      StoragePartitionInfo(
        id = id,
        path = path,
        isAccessible = total > 0L,
        totalBytes = total,
        freeBytes = free,
        usedBytes = used,
        usageFraction = fraction,
        usagePercent = percent,
        totalFormatted = formatBytesGb(total),
        usedFormatted = formatBytesGb(used),
        freeFormatted = formatBytesGb(free),
        status = status,
      )
    }.getOrElse {
      StoragePartitionInfo(
        id = id,
        path = path,
        isAccessible = false,
        totalBytes = 0L,
        freeBytes = 0L,
        usedBytes = 0L,
        usageFraction = 0f,
        usagePercent = 0,
        totalFormatted = "—",
        usedFormatted = "—",
        freeFormatted = "—",
        status = StorageUsageStatus.Optimal,
      )
    }
  }

  private fun findRemovableSdCardDir(): File? {
    return runCatching {
      val externalDirs = context.getExternalFilesDirs(null).orEmpty()
      externalDirs.drop(1).firstOrNull { dir ->
        dir != null &&
          Environment.isExternalStorageRemovable(dir) &&
          Environment.getExternalStorageState(dir) == Environment.MEDIA_MOUNTED
      }
    }.getOrNull()
  }

  private fun collectSystemPaths(sdCardDir: File?): List<SystemPathEntry> {
    val entries = mutableListOf<SystemPathEntry>()

    @Suppress("DEPRECATION")
    fun addPublicDir(friendlyName: String, type: String, description: String) {
      val path = runCatching {
        Environment.getExternalStoragePublicDirectory(type).absolutePath
      }.getOrNull()
      if (!path.isNullOrBlank()) {
        entries += SystemPathEntry(friendlyName, path, description)
      }
    }

    addPublicDir("Zdjęcia DCIM", Environment.DIRECTORY_DCIM, "Domyślny katalog zdjęć i nagrań aparatu.")
    addPublicDir("Pobrane", Environment.DIRECTORY_DOWNLOADS, "Pliki pobrane przez przeglądarkę i aplikacje.")
    addPublicDir("Dokumenty", Environment.DIRECTORY_DOCUMENTS, "Dokumenty użytkownika w pamięci współdzielonej.")
    addPublicDir("Obrazy", Environment.DIRECTORY_PICTURES, "Zrzuty ekranu i zapisane grafiki.")
    addPublicDir("Filmy", Environment.DIRECTORY_MOVIES, "Materiały wideo w pamięci urządzenia.")
    addPublicDir("Muzyka", Environment.DIRECTORY_MUSIC, "Pliki audio i nagrania muzyczne.")

    runCatching { context.cacheDir.absolutePath }.getOrNull()?.let { cachePath ->
      entries += SystemPathEntry(
        friendlyName = "Pamięć podręczna",
        path = cachePath,
        description = "Katalog plików tymczasowych aplikacji (cache).",
      )
    }

    runCatching { context.filesDir.absolutePath }.getOrNull()?.let { filesPath ->
      entries += SystemPathEntry(
        friendlyName = "Dane aplikacji",
        path = filesPath,
        description = "Prywatny katalog plików tej aplikacji.",
      )
    }

    runCatching {
      @Suppress("DEPRECATION")
      Environment.getExternalStorageDirectory().absolutePath
    }.getOrNull()?.let { sharedPath ->
      entries += SystemPathEntry(
        friendlyName = "Pamięć współdzielona",
        path = sharedPath,
        description = "Główny punkt montowania pamięci użytkownika.",
      )
    }

    runCatching { Environment.getRootDirectory().absolutePath }.getOrNull()?.let { rootPath ->
      entries += SystemPathEntry(
        friendlyName = "Partycja systemowa",
        path = rootPath,
        description = "Katalog główny systemu Android (tylko do odczytu).",
      )
    }

    if (sdCardDir != null) {
      entries += SystemPathEntry(
        friendlyName = "Karta SD (katalog aplikacji)",
        path = sdCardDir.absolutePath,
        description = "Punkt dostępu na zamontowanej karcie pamięci microSD.",
      )
    }

    return entries
  }

  private fun formatBytesGb(bytes: Long): String {
    val gb = bytes.toDouble() / BYTES_PER_GB
    return String.format(polishLocale, "%.2f GB", gb)
  }

  private companion object {
    const val BYTES_PER_GB = 1024.0 * 1024.0 * 1024.0
  }
}
