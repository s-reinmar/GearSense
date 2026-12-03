# GearSense

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Android API](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%E2%80%9335)-3DDC84.svg)](#uruchamianie-i-budowanie)
[![CI](https://img.shields.io/badge/GitHub%20Actions-Android%20CI-2088FF.svg)](#ci-github-actions)

**GearSense** to lekka, w pełni lokalna aplikacja diagnostyczna i testowa dla systemu Android, napisana w **Kotlinie** z użyciem **Jetpack Compose** i **Material Design 3** (motyw systemowy, jasny, ciemny, **AMOLED `#000000`** oraz Dynamic Color).

**Zero reklam · Zero trackerów · 100% offline · Bez ciężkich zewnętrznych bibliotek**

---

## Migawki z aplikacji

| Dashboard i wyszukiwarka | Wykres CPU na żywo | Stress-Test CPU i Termiki |
| :---: | :---: | :---: |
| ![Dashboard i wyszukiwarka](docs/screenshots/dashboard_search.svg) | ![Wykres CPU na żywo](docs/screenshots/cpu_live_chart.svg) | ![Stress-Test CPU i Termiki](docs/screenshots/stress_test.svg) |

> Więcej zrzutów ekranu (m.in. wykresy 3-osiowe czujników, testy multi-touch/stereo oraz wykresy pierścieniowe RAM i pamięci) oraz kompletny opis modułów znajdziesz w dokumencie **[FEATURES.md](FEATURES.md)**.

---

## Najważniejsze funkcje (skrót)

Pełna dokumentacja funkcjonalna znajduje się w **[FEATURES.md](FEATURES.md)**. Najważniejsze elementy projektu:

- **16 modułów diagnostycznych i testowych** — System, Procesor, Wyświetlacz, Sieć, Bateria, Android, Urządzenia, Termika, Czujniki, Aplikacje, Kodeki, Katalogi i pamięć, Pliki systemowe, Testy sprzętu, Stress-Test CPU oraz O programie.
- **Natywne wykresy na `Canvas` (bez zewnętrznych bibliotek)** — pierścieniowe (`DonutProgressChart` dla RAM i pamięci), liniowe na żywo (`LiveLineChart` dla CPU, prądu baterii i stress-testu) oraz 3-osiowe (`MultiAxisLiveChart` X/Y/Z dla czujników).
- **Wyszukiwarka na Dashboardzie** — natychmiastowe filtrowanie bez uwzględniania polskich znaków po nazwach modułów i statycznym indeksie parametrów (np. `Vulkan`, `AV1`, `5G`, `NFC`, `getprop`, `440 Hz`) z podpowiedzią dopasowanych słów kluczowych.
- **Interaktywne testy sprzętu** — pełnoekranowy test martwych pikseli (6 kolorów), tablica Multi-Touch, generator stereo 440 Hz (`AudioTrack`) oraz test silnika wibracji (Android 8–15).
- **Bezpieczny Stress-Test CPU i Termiki** — wielowątkowe obciążenie SHA-256 z automatycznym wyłącznikiem termicznym (> 46 °C lub `SEVERE`/`CRITICAL`), zatrzymaniem w tle (`RESUMED`) oraz raportem stabilności.
- **Ustawienia bez restartu aplikacji** — wybór motywu (w tym czysta czerń AMOLED), Material You, jednostek temperatury (`°C`/`°F`) i interwału odświeżania (`1 s` / `2 s` / `5 s`).
- **Eksport raportu Markdown** — jednym kliknięciem generuje raport diagnostyczny ze wszystkich sekcji i otwiera systemowe udostępnianie (`Intent.ACTION_SEND`).

---

## Uruchamianie i budowanie

### Wymagania
- **JDK 17** (np. Eclipse Temurin)
- **Android SDK** (`minSdk = 26`, `targetSdk = 35`)
- Android Studio (Koala / Ladybug lub nowsze) lub wiersz poleceń z Gradle Wrapperem

### Komendy budowania

```bash
# 1. Zbudowanie wersji debug (APK)
./gradlew :app:assembleDebug

# 2. Uruchomienie testów jednostkowych i Robolectric (bez emulatora)
./gradlew :app:testDebugUnitTest

# 3. Zbudowanie zoptymalizowanej wersji Release (R8 minify + shrinkResources)
./gradlew :app:assembleRelease
```

> Pliki kluczy (`*.jks`, `*.keystore`, `keystore.properties`) są zablokowane w `.gitignore` — konfiguracja Release w `app/build.gradle.kts` bezpiecznie obsługuje brak lokalnego klucza na środowiskach CI, a reguły `app/proguard-rules.pro` chronią modele raportu i wywołania `SystemProperties`.

---

## CI (GitHub Actions)

Projekt zawiera gotowy workflow **[.github/workflows/android-ci.yml](.github/workflows/android-ci.yml)**:

- **Wyzwalacze:** każdy `push` oraz `pull_request` do gałęzi `main`.
- **Środowisko:** `ubuntu-latest`, **JDK 17 (Temurin)**, cache zależności przez `gradle/actions/setup-gradle@v4`.
- **Zadanie:** uruchamia `./gradlew assembleDebug` i publikuje gotowy plik APK jako artefakt **`gearsense-debug-apk`** do pobrania w zakładce *Actions* (retencja: 14 dni).

---

## Licencja

Projekt jest udostępniany na licencji **GNU General Public License v3.0 (`GPL-3.0-or-later`)**.

- Szczegóły znajdują się w pliku **[LICENSE](LICENSE)** oraz w oficjalnej treści licencji [GNU GPLv3 (FSF)](https://www.gnu.org/licenses/gpl-3.0.html).
- Wszelkie modyfikacje i dystrybucje pochodne muszą zachować licencję GPLv3 oraz udostępniać odpowiedni kod źródłowy (copyleft).

Copyright (c) 2026 by s-reinmar
