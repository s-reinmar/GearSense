# GearSense

Minimalistyczna, w pełni lokalna aplikacja diagnostyczna dla systemu Android napisana w **Kotlinie** z użyciem **Jetpack Compose** i **Material Design 3** (tryb jasny, ciemny oraz Dynamic Color).

**Zero reklam · Zero trackerów · 100% offline**

---

## Najważniejsze możliwości (MVP)

- **Dashboard z żywymi podsumowaniami** — dwukolumnowa siatka 14 modułów z bieżącymi wskaźnikami na kafelkach (m.in. zajętość RAM, poziom i ładowanie baterii, status termiczny, pamięć wewnętrzna, odświeżanie ekranu, stan sieci).
- **Eksport raportu Markdown** — przycisk **Eksportuj raport** w górnym pasku Dashboardu generuje kompletny raport ze wszystkich sekcji w tle (`Dispatchers.IO`) i otwiera systemowe okno udostępniania (`Intent.ACTION_SEND`).
- **Kopiowanie jednym kliknięciem** — każdy wiersz informacyjny i kafelek metryki kopiuje wartość do schowka.
- **Odporność na ograniczenia Androida (SELinux)** — brak dostępu do chronionych plików `/proc` lub `/sys` nie powoduje awarii aplikacji, lecz wyświetla czytelny komunikat *„Ograniczone przez system Android”*.

---

## Zaimplementowane moduły (14/14)

| # | Sekcja | Zakres danych |
|---|--------|---------------|
| 1 | **System** | Model, producent, nazwa kodowa (`Build.DEVICE`), płyta główna, pamięć RAM (`ActivityManager.MemoryInfo` z paskiem postępu i wartościami w GB) oraz czas działania systemu (Uptime). |
| 2 | **Procesor** | Architektura CPU, wspierane ABI, liczba rdzeni fizycznych, bezpieczny odczyt `/proc/cpuinfo` i `sysfs` oraz podgląd taktowania rdzeni na żywo (odświeżanie co 1,5 s przez `Flow`). |
| 3 | **Wyświetlacz** | Fizyczna rozdzielczość w px, proporcje, wyliczona przekątna w calach, zagęszczenie DPI + klasa (`xxhdpi` itd.), aktualne odświeżanie (Hz), lista trybów `Display.Mode`, HDR10, Dolby Vision oraz Wide Color Gamut. |
| 4 | **Sieć** | `ConnectivityManager` i `NetworkCapabilities`: Wi-Fi (status, pasmo 2.4/5/6 GHz, prędkość linku, lokalny adres IP, opcjonalne SSID na żądanie) oraz sieć komórkowa (operator, 5G/LTE/3G/2G, roaming). |
| 5 | **Bateria** | Reaktywny nasłuch `ACTION_BATTERY_CHANGED` przez `callbackFlow`: poziom %, status, źródło zasilania (AC / USB / Bezprzewodowe), kondycja, technologia, temperatura (°C), napięcie (V) i bieżący prąd w mA (`BATTERY_PROPERTY_CURRENT_NOW`). |
| 6 | **Android** | Wersja systemu, poziom API, data poprawki bezpieczeństwa (Security Patch), Project Treble, Seamless Updates (A/B), wersja Google Play Services, szyfrowanie pamięci, strefa czasowa, język oraz status opcji programistycznych i debugowania USB (ADB). |
| 7 | **Urządzenia** | GPU (renderer, producent, OpenGL ES, Vulkan), aparaty (`CameraManager`: Tył/Przód, rozdzielczość w MP, przysłony, ogniskowe, poziom wsparcia Camera2) oraz moduły sprzętowe (NFC, Bluetooth LE, Biometria, eSIM, GPS, USB OTG). |
| 8 | **Termika** | Status termiczny z `PowerManager.getCurrentThermalStatus()` (Android 10+) z polskimi etykietami (*Optymalna*, *Lekkie nagrzanie*, *Throttling* itd.) oraz bezpieczny odczyt stref termicznych z mapowaniem nazw (Procesor, GPU, Bateria, Obudowa). |
| 9 | **Czujniki** | Lista czujników z `SensorManager` pogrupowana na **Ruch**, **Pozycja** i **Środowisko** z nazwą, producentem, poborem prądu (mA) i odczytem na żywo (`lx`, `hPa`, `m/s²`, `µT`). Nasłuchiwanie jest rejestrowane wyłącznie w stanie `Lifecycle.State.RESUMED`. |
| 10 | **Aplikacje** | Lista zainstalowanych aplikacji (`PackageManager`) z filtrami **Użytkownika / Systemowe**, wyszukiwarką po nazwie lub pakiecie, leniwie ładowanymi ikonami, wersją, datą aktualizacji oraz ostrzeżeniem `Warning` dla `Target SDK < 30`. |
| 11 | **Kodeki** | Lista kodeków z `MediaCodecList` z podziałem na **Wideo / Audio** oraz **Dekodery / Enkodery**, tłumaczeniem MIME na czytelne nazwy (np. `video/hevc` → `H.265 (HEVC)`, `video/av01` → `AV1`) i oznaczeniem **Sprzętowy (HW)** vs **Programowy (SW)**. |
| 12 | **Katalogi i pamięć** | Użycie przestrzeni (`StatFs`) dla pamięci wewnętrznej, karty SD (jeśli obecna) i partycji systemowej z paskami postępu w GB oraz rozwijana sekcja **Ścieżki systemowe** z kopiowaniem ścieżek. |
| 13 | **Pliki systemowe** | Bezpieczny, pogrupowany podgląd właściwości `Build` / `getprop` (bez roota), właściwości JVM oraz zmiennych środowiskowych (`System.getenv()`) z wyszukiwarką i filtrami. |
| 14 | **O programie** | Nazwa aplikacji, wersja, identyfikator pakietu oraz deklaracja prywatności (*Zero reklam / Zero trackerów*). |

---

## Stos technologiczny i wymagania

- **Język:** Kotlin
- **UI:** Jetpack Compose + Material Design 3 (Dark / Light + Dynamic Color)
- **Architektura:** MVVM (`ViewModel`, `StateFlow`, `collectAsStateWithLifecycle`, warstwa repozytoriów w `data/`)
- **Nawigacja:** `androidx.navigation:navigation-compose`
- **Ikony:** `androidx.compose.material:material-icons-extended`
- **Asynchroniczność:** Kotlin Coroutines & Flow (`Dispatchers.IO`, `callbackFlow`)
- **Konfiguracja SDK:** `minSdk = 26` (Android 8.0), `targetSdk = 35` (Android 15)
- **System budowania:** Gradle Kotlin DSL (`build.gradle.kts`) z Version Catalog (`gradle/libs.versions.toml`)
- **Lekki zestaw zależności:** celowo bez Hilt, Koin, Room i ciężkich bibliotek zewnętrznych.

---

## Struktura projektu

```text
app/src/main/java/com/gearsense/app/
├── MainActivity.kt                  # Scaffold, TopAppBar, NavHost, eksport raportu
├── data/
│   ├── AndroidSystemRepository.kt   # Wersja OS, Security Patch, Treble, A/B, GMS, ADB
│   ├── AppsRepository.kt            # Lista pakietów i cache ikon
│   ├── BatteryRepository.kt         # callbackFlow na ACTION_BATTERY_CHANGED + prąd mA
│   ├── CodecsRepository.kt          # MediaCodecList, mapowanie MIME, HW/SW
│   ├── CpuRepository.kt             # Architektura, /proc/cpuinfo, live sysfs cpufreq
│   ├── DeviceReportGenerator.kt     # Generator raportu Markdown ze wszystkich sekcji
│   ├── DevicesRepository.kt         # EGL14/OpenGL ES, Vulkan, Camera2, cechy sprzętowe
│   ├── DisplayRepository.kt         # Rozdzielczość, przekątna, DPI, Display.Mode, HDR
│   ├── NetworkRepository.kt         # ConnectivityManager, Wi-Fi, sieć komórkowa
│   ├── SensorsRepository.kt         # SensorManager z grupowaniem i live odczytami
│   ├── StorageRepository.kt         # StatFs (wewnętrzna, SD, system) i ścieżki
│   ├── SystemPropsRepository.kt     # Build, bezpieczne getprop, JVM, getenv
│   ├── SystemRepository.kt          # Build, ActivityManager.MemoryInfo, Uptime
│   └── ThermalRepository.kt         # PowerManager thermal status + strefy /sys/class/thermal
└── ui/
    ├── components/
    │   └── CommonComponents.kt      # MetricSectionCard, ReadableInfoRow, StatusBadge,
    │                                # MetricProgressRow, LiveMetricTileGrid
    ├── navigation/
    │   └── Screen.kt                # Enum 14 sekcji i trasy nawigacji
    ├── screens/
    │   ├── DashboardScreen.kt       # Siatka 14 kafelków z żywymi podsumowaniami
    │   ├── SystemScreen.kt
    │   ├── CpuScreen.kt
    │   ├── DisplayScreen.kt
    │   ├── NetworkScreen.kt
    │   ├── BatteryScreen.kt
    │   ├── AndroidScreen.kt
    │   ├── DevicesScreen.kt
    │   ├── ThermalScreen.kt
    │   ├── SensorsScreen.kt
    │   ├── AppsScreen.kt
    │   ├── CodecsScreen.kt
    │   ├── StorageScreen.kt
    │   ├── SystemPropsScreen.kt
    │   └── AboutScreen.kt
    └── theme/
        ├── Color.kt
        ├── Theme.kt
        └── Type.kt
```

---

## Uprawnienia

Aplikacja minimalizuje zakres uprawnień i nie wymusza zgód przy uruchomieniu:

- `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` — podstawowy stan połączeń i parametrów sieci.
- `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` — **wyłącznie na żądanie użytkownika** po kliknięciu przycisku *„Pokaż nazwę sieci (wymaga uprawnienia)”* w sekcji Sieć.
- `READ_PHONE_STATE` — **wyłącznie na żądanie użytkownika** do odczytu szczegółowego typu sieci komórkowej (5G/LTE/3G) na Androidzie 11+.
- `QUERY_ALL_PACKAGES` oraz `<queries>` dla `com.google.android.gms` — odczyt listy zainstalowanych aplikacji w module **Aplikacje** oraz wersji Google Play Services w module **Android**.

---

## Budowanie i testy

```bash
# Zbudowanie wersji debug
gradle :app:assembleDebug

# Uruchomienie testów jednostkowych i Robolectric
gradle :app:testDebugUnitTest
```

---

## Licencja

Projekt jest chroniony licencją **GNU General Public License v3.0 (GPL-3.0-or-later)** — szczegóły w pliku [LICENSE](LICENSE) oraz w oficjalnej treści licencji [GNU GPLv3](https://www.gnu.org/licenses/gpl-3.0.html). Wszelkie modyfikacje i dystrybucje pochodne muszą zachować licencję GPLv3 oraz udostępniać kod źródłowy.

Copyright (c) 2026 by s-reinmar
