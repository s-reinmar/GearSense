package com.gearsense.app.ui.navigation

import java.text.Normalizer
import java.util.Locale

data class ScreenSearchResult(
  val screen: Screen,
  val displayNumber: Int,
  val matchedKeywords: List<String>,
)

/**
 * Static keyword index mapping each [Screen] category to searchable hardware/system parameters
 * for instant, offline diacritic-insensitive filtering on the Dashboard.
 */
object SearchIndex {
  private val diacriticsRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
  private val whitespaceRegex = Regex("\\s+")

  val keywordsByScreen: Map<Screen, List<String>> = mapOf(
    Screen.SYSTEM to listOf(
      "Model",
      "Producent",
      "Nazwa kodowa",
      "Płyta główna",
      "RAM",
      "Pamięć operacyjna",
      "Uptime",
      "Czas działania",
      "Build",
      "Hardware",
    ),
    Screen.PROCESSOR to listOf(
      "CPU",
      "Procesor",
      "ARM",
      "64-bit",
      "ABI",
      "Rdzenie",
      "Taktowanie",
      "MHz",
      "GHz",
      "SoC",
      "cpuinfo",
      "sysfs",
      "Wykres CPU",
    ),
    Screen.DISPLAY to listOf(
      "Ekran",
      "Rozdzielczość",
      "Przekątna",
      "DPI",
      "PPI",
      "Odświeżanie",
      "Hz",
      "120 Hz",
      "HDR10",
      "Dolby Vision",
      "Wide Color",
      "P3",
      "sRGB",
    ),
    Screen.NETWORK to listOf(
      "Wi-Fi",
      "SSID",
      "Pasmo",
      "2.4 GHz",
      "5 GHz",
      "6 GHz",
      "IP",
      "Prędkość linku",
      "Sieć komórkowa",
      "Operator",
      "5G",
      "LTE",
      "3G",
      "Roaming",
      "SIM",
    ),
    Screen.BATTERY to listOf(
      "Prąd",
      "mA",
      "Ładowanie",
      "Rozładowywanie",
      "Napięcie",
      "Kondycja",
      "Temperatura",
      "Li-ion",
      "USB",
      "AC",
      "Bezprzewodowe",
      "Wykres prądu",
    ),
    Screen.ANDROID to listOf(
      "Wersja Androida",
      "API",
      "SDK",
      "Security Patch",
      "Poprawka bezpieczeństwa",
      "Project Treble",
      "Seamless Updates",
      "A/B",
      "Google Play Services",
      "Szyfrowanie",
      "FBE",
      "Strefa czasowa",
      "Język",
      "Opcje programistyczne",
      "ADB",
      "Debugowanie USB",
    ),
    Screen.DEVICES to listOf(
      "GPU",
      "Vulkan",
      "OpenGL ES",
      "Aparat",
      "Kamera",
      "Camera2",
      "Obiektyw",
      "Przysłona",
      "Ogniskowa",
      "NFC",
      "eSIM",
      "Bluetooth LE",
      "Biometria",
      "GPS",
      "USB OTG",
    ),
    Screen.THERMAL to listOf(
      "Termika",
      "Temperatura",
      "Throttling",
      "PowerManager",
      "Strefy termiczne",
      "Nagrzanie",
      "Procesor",
      "GPU",
      "Bateria",
      "Obudowa",
    ),
    Screen.SENSORS to listOf(
      "Akcelerometr",
      "Żyroskop",
      "Magnetometr",
      "Kompas",
      "Grawitacja",
      "Przyspieszenie liniowe",
      "Czujnik światła",
      "Barometr",
      "Ciśnienie",
      "Zbliżeniowy",
      "Kroki",
      "Wykres 3-osiowy",
      "X/Y/Z",
    ),
    Screen.APPS to listOf(
      "Aplikacje",
      "Pakiety",
      "Systemowe",
      "Użytkownika",
      "Target SDK",
      "API",
      "Wersja",
      "PackageManager",
    ),
    Screen.CODECS to listOf(
      "HEVC",
      "H.265",
      "AV1",
      "H.264",
      "AVC",
      "VP9",
      "AAC",
      "Opus",
      "Wideo",
      "Audio",
      "Dekoder",
      "Enkoder",
      "Sprzętowy (HW)",
      "Programowy (SW)",
      "MIME",
    ),
    Screen.DIRECTORIES to listOf(
      "Pamięć wewnętrzna",
      "Karta SD",
      "Partycja systemowa",
      "StatFs",
      "Wolne miejsce",
      "Katalogi",
      "DCIM",
      "Pobrane",
      "Cache",
      "Ścieżki",
    ),
    Screen.SYSTEM_FILES to listOf(
      "getprop",
      "Build",
      "JVM",
      "getenv",
      "Zmienne środowiskowe",
      "Właściwości systemowe",
      "ro.*",
    ),
    Screen.HARDWARE_TESTS to listOf(
      "Martwe piksele",
      "Ekran",
      "Multi-Touch",
      "Dotyk",
      "Stereo",
      "Głośniki",
      "Lewy kanał",
      "Prawy kanał",
      "440 Hz",
      "AudioTrack",
      "Wibracje",
      "Haptyka",
    ),
    Screen.STRESS_TEST to listOf(
      "Stress-Test",
      "Benchmark",
      "Obciążenie CPU",
      "Throttling",
      "Stabilność",
      "SHA-256",
      "kOps/s",
      "MOps/s",
      "Temperatura baterii",
      "Pobór prądu",
      "Termika",
      "Kill-Switch",
    ),
    Screen.ABOUT to listOf(
      "GearSense",
      "Wersja",
      "Prywatność",
      "Offline",
      "Zero reklam",
      "Zero trackerów",
      "Licencja",
      "GPLv3",
    ),
  )

  private val normalizedKeywordsByScreen: Map<Screen, List<Pair<String, String>>> =
    keywordsByScreen.mapValues { (_, keywords) ->
      keywords.map { keyword -> keyword to normalize(keyword) }
    }

  fun filterScreens(
    query: String,
    titleProvider: (Screen) -> String,
    descriptionProvider: (Screen) -> String,
    maxHintKeywords: Int = 3,
  ): List<ScreenSearchResult> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) {
      return Screen.entries.mapIndexed { index, screen ->
        ScreenSearchResult(
          screen = screen,
          displayNumber = index + 1,
          matchedKeywords = emptyList(),
        )
      }
    }

    val tokens = normalize(trimmed)
      .split(whitespaceRegex)
      .filter { it.isNotEmpty() }

    if (tokens.isEmpty()) {
      return Screen.entries.mapIndexed { index, screen ->
        ScreenSearchResult(
          screen = screen,
          displayNumber = index + 1,
          matchedKeywords = emptyList(),
        )
      }
    }

    return Screen.entries.mapIndexedNotNull { index, screen ->
      val normalizedTitle = normalize(titleProvider(screen))
      val normalizedDescription = normalize(descriptionProvider(screen))
      val indexedKeywords = normalizedKeywordsByScreen[screen].orEmpty()

      val allTokensMatch = tokens.all { token ->
        normalizedTitle.contains(token) ||
          normalizedDescription.contains(token) ||
          indexedKeywords.any { (_, normalizedKeyword) -> normalizedKeyword.contains(token) }
      }

      if (!allTokensMatch) {
        return@mapIndexedNotNull null
      }

      val startsWithMatches = LinkedHashSet<String>()
      val containsMatches = LinkedHashSet<String>()
      for ((displayKeyword, normalizedKeyword) in indexedKeywords) {
        if (tokens.any { token -> normalizedKeyword.startsWith(token) }) {
          startsWithMatches.add(displayKeyword)
        } else if (tokens.any { token -> normalizedKeyword.contains(token) }) {
          containsMatches.add(displayKeyword)
        }
      }

      val matchedKeywords = (startsWithMatches + containsMatches).take(maxHintKeywords)
      ScreenSearchResult(
        screen = screen,
        displayNumber = index + 1,
        matchedKeywords = matchedKeywords,
      )
    }
  }

  private fun normalize(text: String): String {
    val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
    return diacriticsRegex.replace(decomposed, "")
      .replace('ł', 'l')
  }
}
