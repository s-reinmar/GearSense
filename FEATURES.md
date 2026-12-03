# Funkcje aplikacji GearSense

Kompletny przewodnik po modułach diagnostycznych, wykresach czasu rzeczywistego, wyszukiwarce, interaktywnych testach sprzętu oraz zabezpieczeniach zaimplementowanych w **GearSense**.

Wszystkie mechanizmy działają w 100% lokalnie (bez dostępu do internetu, bez reklam i bez zewnętrznych bibliotek wykresowych lub DI). Ciężkie odczyty wykonują się na `Dispatchers.IO`, a zablokowane przez politykę SELinux ścieżki systemowe prezentują bezpieczny komunikat *„Ograniczone przez system Android”*.

---

## 1. Dashboard i inteligentna wyszukiwarka (`SearchIndex`)

![Dashboard i wyszukiwarka GearSense](docs/screenshots/dashboard_search.svg)

Ekran główny prezentuje dwukolumnową siatkę **16 modułów** z żywymi etykietami stanu na kafelkach (m.in. `%` RAM, `%` i ładowanie baterii, status termiczny, odświeżanie w `Hz`, stan Wi-Fi/sieci komórkowej, zajętość pamięci wewnętrznej oraz liczba czujników).

### Jak działa wyszukiwarka na Dashboardzie?
- **Statyczny indeks słów kluczowych (`ui/navigation/SearchIndex.kt`)** — każdy z 16 ekranów ma przypisaną listę terminów technicznych i potocznych w języku polskim i angielskim, m.in.:
  - **Urządzenia:** `GPU`, `Vulkan`, `OpenGL ES`, `Aparat`, `Camera2`, `NFC`, `eSIM`, `Bluetooth LE`, `Biometria`, `GPS`, `USB OTG`.
  - **Kodeki:** `HEVC`, `H.265`, `AV1`, `H.264`, `VP9`, `AAC`, `Opus`, `Dekoder`, `Enkoder`, `HW`, `SW`, `MIME`.
  - **Bateria:** `Prąd`, `mA`, `Ładowanie`, `Napięcie`, `Kondycja`, `Temperatura`, `Li-ion`, `USB`, `AC`, `Bezprzewodowe`.
  - **Stress-Test CPU:** `Stress-Test`, `Benchmark`, `Throttling`, `Stabilność`, `SHA-256`, `kOps/s`, `MOps/s`, `Kill-Switch`.
- **Normalizacja polskich znaków (diakrytyków)** — wpisanie np. `zyroskop`, `pamiec`, `prad` lub `ladowanie` bez znaków diakrytycznych (normalizacja Unicode NFD + mapowanie `ł → l`) dopasowuje właściwe moduły w czasie rzeczywistym.
- **Dopasowanie wielowyrazowe i priorytetyzacja** — wyszukiwarka rozbija zapytanie na tokeny i dopasowuje jednocześnie nazwę kategorii, opis oraz indeksowane słowa kluczowe (w pierwszej kolejności trafienia prefiksowe `startsWith`).
- **Podpowiedzi dopasowań pod kafelkiem** — pod pasującym kafelkiem pojawia się pigułka z konkretnymi trafieniami (np. *„Zawiera: Vulkan, GPU, NFC”*).
- **Szybkie czyszczenie i pusty stan** — przycisk **`X`** natychmiast przywraca pełną siatkę, a brak wyników wyświetla czytelny komunikat z przyciskiem resetu wyszukiwania.

---

## 2. Natywne wykresy w Jetpack Compose (`ChartComponents.kt`)

Wszystkie wykresy zostały zaimplementowane od zera na natywnym `Canvas` w Jetpack Compose z użyciem tokenów `MaterialTheme.colorScheme` (bez zewnętrznych zależności w Gradle). Historia odczytów jest przechowywana w lekkich buforach kołowych `ArrayDeque` o stałym rozmiarze (60 próbek), minimalizując alokacje pamięci.

### Wykres pierścieniowy (`DonutProgressChart`) — System i Pamięć

![Wykres pierścieniowy DonutProgressChart dla pamięci RAM i pamięci wewnętrznej](docs/screenshots/system_donut_ram.svg)

- Stosowany w modułach **System** (pamięć operacyjna RAM) oraz **Katalogi i pamięć** (pamięć wewnętrzna `StatFs`).
- Animowany łuk z zaokrąglonymi końcami (`StrokeCap.Round`), subtelną poświatą i etykietą procentową w środku.

### Wykres liniowy na żywo (`LiveLineChart`) — Procesor i Bateria

![Wykres taktowania CPU na żywo i kafelki rdzeni](docs/screenshots/cpu_live_chart.svg)

- **Procesor (`CpuScreen`):** płynna krzywa monotonicznego splajnu Beziera z gradientem pod wykresem, przerywaną siatką pomocniczą, pulsującym punktem końcowym oraz etykietami `Aktualnie / Min / Maks` dla średniego taktowania rdzeni (MHz) w buforze 60 próbek. Interwał odświeżania (`1 s` / `2 s` / `5 s`) reaguje natychmiast na ustawienia z `SettingsRepository`.
- **Bateria (`BatteryScreen`):** karta **Historia prądu (mA)** zbierająca 60 ostatnich odczytów prądu ładowania/rozładowania (`BATTERY_PROPERTY_CURRENT_NOW`), automatycznie zatrzymująca odpytywanie po opuszczeniu ekranu.

### Wykres 3-osiowy (`MultiAxisLiveChart`) — Czujniki

![Wykres 3-osiowy MultiAxisLiveChart dla akcelerometru](docs/screenshots/sensors_multiaxis.svg)

- Dostępny w **Czujnikach (`SensorsScreen`)** dla czujników 3-osiowych: **Akcelerometr**, **Żyroskop**, **Magnetometr**, **Grawitacja** oraz **Przyspieszenie liniowe** (wraz z wariantami nieskalibrowanymi).
- **Karty domyślnie zwinięte** — kliknięcie rozwija wykres 3-liniowy (osie `X`, `Y`, `Z` z legendą kolorystyczną u góry, wspólną skalą i zaznaczoną linią zera).
- **Ochrona wydajności i baterii:**
  - Throttling odświeżania do ok. **18 FPS** (`55 ms`), dzięki czemu Compose nie wykonuje zbędnych rekompozycji.
  - Izolowany `StateFlow` na kartę — aktualizacje wykresu nie przerysowują pozostałych pozycji `LazyColumn`.
  - Przycisk **Pauza / Wznów** zamrażający krzywą i natychmiast wyrejestrowujący `SensorEventListener`.
  - Zwijanie karty, wyjście z ekranu lub zejście ze stanu `Lifecycle.State.RESUMED` natychmiast zwalnia nasłuch czujników.

---

## 3. Interaktywne testy sprzętu (`HardwareTestScreen`)

![Ekran Testy sprzętu: martwe piksele, multi-touch, stereo 440 Hz i haptyka](docs/screenshots/hardware_tests.svg)

Moduł **Testy sprzętu** oferuje 4 samodzielne narzędzia diagnostyczne bez zewnętrznych bibliotek:

1. **Test martwych pikseli (Ekran)** — uruchamia pełnoekranowy tryb dialogowy z ukrytymi paskami systemowymi (status bar + navigation bar). Każde dotknięcie przełącza tło w pętli: **Czerwony → Zielony → Niebieski → Biały → Czarny → Szary**. Na starcie wyświetla wskazówkę wyjścia (przytrzymanie palca lub przycisk Wstecz przywraca paski systemowe).
2. **Test Multi-Touch** — dedykowany obszar `Canvas` przechwytujący zdarzenia wielodotyku (bez konfliktu z przewijaniem ekranu), rysujący kolorowe okręgi ze współrzędnymi `(x, y)` pod każdym palcem oraz zliczający **aktywne** i **maksymalne** jednoczesne punkty dotyku (z przyciskiem Resetuj).
3. **Test Stereo (Głośniki)** — dwa osobne przyciski (**Lewy kanał**, **Prawy kanał**) generujące w pamięci czysty, krótki ton sinusoidalny **440 Hz** (16-bit PCM z łagodnym fade-in/fade-out 20 ms) przez `AudioTrack` (`MODE_STATIC`) z panoramą ustawioną niezależnie na lewy lub prawy kanał.
4. **Test Wibracji (Haptyka)** — bezpieczna obsługa silników wibracyjnych dla Androida 8–15 (`Vibrator` / `VibratorManager`): krótki impuls kliknięcia oraz dłuższy wzorzec wibracji (z detekcją obecności sprzętu).

---

## 4. Bezpieczny Stress-Test CPU i Termiki (`StressTestScreen`)

![Ekran Stress-Test CPU i Termiki z wykresami wydajności, temperatury i podsumowaniem](docs/screenshots/stress_test.svg)

Moduł pozwala ocenić stabilność wydajności urządzenia pod długotrwałym obciążeniem wielordzeniowym i wykryć moment wejścia throttlingu termicznego.

### Silnik obciążenia (`StressTestEngine.kt`)
- Uruchamia liczbę korutyn na `Dispatchers.Default` równą `Runtime.getRuntime().availableProcessors()`.
- Każda korutyna wykonuje deterministyczne hashowanie **SHA-256** w pętli o zerowej alokacji obiektów (wielokrotne użycie buforów bajtowych eliminuje zakłócenia ze strony GC) z częstym sprawdzaniem `ensureActive()` zapewniającym natychmiastowe zatrzymanie.
- Co 1 sekundę zlicza łączną przepustowość wszystkich wątków (bez kontencji dzięki `LongAdder`, prezentowaną w `kOps/s` lub `MOps/s`) oraz równolegle odczytuje temperaturę baterii, bieżący prąd (mA) i status `PowerManager.getCurrentThermalStatus()`.

### Obowiązkowe zabezpieczenia sprzętowe
- **Wybór czasu przed startem:** `1 min` | `3 min` (domyślnie) | `5 min` + przycisk **Start / Stop**.
- **Automatyczny wyłącznik termiczny (Safety Kill-Switch):** natychmiast anuluje obciążenie i wyświetla wyraźny baner ostrzegawczy, jeśli:
  - temperatura baterii przekroczy **`46 °C`** (`114,8 °F`), **LUB**
  - system Android zgłosi stan **`THERMAL_STATUS_SEVERE`**, **`CRITICAL`** (lub wyższy) — również asynchronicznie przez `OnThermalStatusChangedListener`.
- **Auto-stop w tle (`Lifecycle.State.RESUMED`):** opuszczenie ekranu, minimalizacja aplikacji lub zablokowanie telefonu natychmiast anuluje wszystkie korutyny robocze.
- **Aktywny ekran:** podczas trwania testu ustawiana jest flaga `FLAG_KEEP_SCREEN_ON`, która zostaje automatycznie zdjęta po zatrzymaniu lub opuszczeniu ekranu.

### Wykresy na żywo i Podsumowanie
- **Wykres 1 (`LiveLineChart`):** wydajność CPU jako `%` względem wyniku szczytowego — spadek krzywej poniżej 100% natychmiast wskazuje moment rozpoczęcia throttlingu.
- **Wykres 2 (`LiveLineChart`):** wzrost temperatury baterii w czasie w jednostce wybranej w Ustawieniach (`°C` lub `°F`).
- **Kafelki bieżące:** odliczanie czasu do końca (`mm:ss`), aktualny pobór prądu (`mA`) oraz status termiczny (`StatusBadge`).
- **Karta podsumowania (`MetricSectionCard`):**
  - **Stabilność wydajności (%)** — stosunek średniej z ostatnich 30 s (lub wyniku minimalnego przy krótszych testach) do wyniku szczytowego,
  - **Wynik szczytowy, średni i minimalny**,
  - **Maksymalna temperatura baterii** oraz **szczytowy pobór prądu (mA)**,
  - Przycisk **Kopiuj podsumowanie** zapisujący sformatowany raport do schowka.

---

## 5. Ekran Ustawienia i tryb AMOLED (`SettingsScreen`)

Dostępny z ikony koła zębatego w górnym pasku Dashboardu. Preferencje zapisywane są lekko w `SharedPreferences` przez `SettingsRepository` ze współdzielonym `StateFlow`, więc każda zmiana działa **natychmiast bez restartu aplikacji**:

- **Motyw aplikacji:** `Systemowy` | `Jasny` | `Ciemny` | **`AMOLED`** (czysta czerń `#000000` dla tła i powierzchni z subtelnymi kontenerami `#0A0A0A`–`#222222` i dynamicznym kontrastem pasków systemowych).
- **Dynamiczne kolory (Material You):** przełącznik włącz/wyłącz dla Androida 12+ (API 31+), współpracujący również z trybem AMOLED.
- **Jednostka temperatury:** `°C` (domyślnie) lub `°F` — stosowana natychmiast w modułach **Bateria**, **Termika** oraz **Stress-Test CPU**.
- **Interwał odświeżania na żywo:** `1 s` | `2 s` (domyślnie) | `5 s` — stosowany w sekcji **Procesor**, **Bateria** i **Termika**.

---

## 6. Pełna lista 16 modułów diagnostycznych

| # | Moduł | Szczegółowy zakres informacji i narzędzi |
|---|-------|------------------------------------------|
| 1 | **System** | Model, producent, nazwa kodowa (`Build.DEVICE`), płyta główna, wykres pierścieniowy `DonutProgressChart` pamięci RAM (`ActivityManager.MemoryInfo`) w GB oraz Uptime urządzenia. |
| 2 | **Procesor** | Architektura CPU, wspierane ABI (64/32-bit), liczba rdzeni, bezpieczny odczyt `/proc/cpuinfo` i `sysfs`, wykres `LiveLineChart` średniego taktowania (60 próbek) oraz kafelki częstotliwości każdego rdzenia. |
| 3 | **Wyświetlacz** | Fizyczna rozdzielczość (px), proporcje, szacowana przekątna (cale), DPI/PPI, aktualne odświeżanie (Hz), pełna lista trybów `Display.Mode`, HDR10, Dolby Vision oraz Wide Color Gamut (Display P3 / sRGB). |
| 4 | **Sieć** | `ConnectivityManager` i `NetworkCapabilities`: Wi-Fi (status, pasmo 2.4/5/6 GHz, prędkość linku, lokalny adres IP, opcjonalne SSID na żądanie) oraz sieć komórkowa (operator, 5G/LTE/3G/2G, roaming). |
| 5 | **Bateria** | Reaktywny nasłuch `ACTION_BATTERY_CHANGED` (`callbackFlow`): poziom %, status ładowania, źródło (AC/USB/Bezprzewodowe/Stacja), kondycja, technologia, temperatura (`°C`/`°F`), napięcie (V), prąd (mA) i wykres `LiveLineChart` historii prądu. |
| 6 | **Android** | Wersja systemu, poziom API, data poprawki bezpieczeństwa (Security Patch), Project Treble, Seamless Updates (A/B), wersja Google Play Services, szyfrowanie pamięci (FBE/FDE), strefa czasowa, język, opcje programistyczne i status ADB. |
| 7 | **Urządzenia** | GPU (renderer, producent, OpenGL ES, Vulkan z poziomem sprzętowym), aparaty (`CameraManager`: Tył/Przód/Zewnętrzny, rozdzielczość MP, przysłony, ogniskowe, poziom Camera2) oraz moduły NFC, Bluetooth LE, Biometria, eSIM, GPS i USB OTG. |
| 8 | **Termika** | Status termiczny z `PowerManager.getCurrentThermalStatus()` (Android 10+) z polskimi etykietami (*Optymalna* → *Throttling* → *Krytyczna*) oraz odczyt dostępnych stref `/sys/class/thermal` z mapowaniem (Procesor, GPU, Bateria, Obudowa) w `°C`/`°F`. |
| 9 | **Czujniki** | Wszystkie czujniki z `SensorManager` z filtrami **Ruch / Pozycja / Środowisko**, producentem, poborem prądu (mA), odczytem na żywo oraz rozwijanym wykresem 3-osiowym `MultiAxisLiveChart` (X/Y/Z, ~18 FPS, Pauza/Wznów). |
| 10 | **Aplikacje** | Lista zainstalowanych pakietów (`PackageManager`) z filtrami **Użytkownika / Systemowe**, wyszukiwarką, leniwie ładowanymi ikonami, wersją, datą aktualizacji oraz ostrzeżeniem dla `Target SDK < 30`. |
| 11 | **Kodeki** | Lista kodeków `MediaCodecList` z podziałem na **Wideo / Audio** oraz **Dekodery / Enkodery**, tłumaczeniem MIME (np. `video/hevc → H.265`, `video/av01 → AV1`) i oznaczeniem **Sprzętowy (HW)** vs **Programowy (SW)**. |
| 12 | **Katalogi i pamięć** | Analiza przestrzeni (`StatFs`) z wykresem pierścieniowym `DonutProgressChart` dla pamięci wewnętrznej oraz kartami karty SD i partycji systemowej + rozwijana sekcja **Ścieżki systemowe** (DCIM, Pobrane, Cache) z kopiowaniem. |
| 13 | **Pliki systemowe** | Bezpieczny, pogrupowany podgląd właściwości `Build` / `getprop` (bez roota), właściwości JVM oraz zmiennych środowiskowych (`System.getenv()`) z filtrami i wyszukiwarką. |
| 14 | **Testy sprzętu** | Interaktywny zestaw 4 testów: Martwe piksele (pełny ekran, 6 kolorów), Multi-Touch (`Canvas`), Stereo 440 Hz (`AudioTrack`) oraz Wibracje / Haptyka (Android 8–15). |
| 15 | **Stress-Test CPU** | Wielowątkowy benchmark SHA-256 z wyłącznikiem termicznym (> 46 °C / `SEVERE`), zatrzymaniem w tle, wykresami wydajności i temperatury oraz kartą podsumowania stabilności. |
| 16 | **O programie** | Informacje o wersji, identyfikatorze pakietu, architekturze i deklaracji prywatności (*Zero reklam / Zero trackerów*). |

---

## 7. Eksport raportu i prywatność

- **Eksport raportu Markdown (`DeviceReportGenerator.kt`):** przycisk **Eksportuj raport** na Dashboardzie zbiera w tle (`Dispatchers.IO`) migawkę ze wszystkich sekcji diagnostycznych i otwiera systemowe okno udostępniania (`Intent.ACTION_SEND`, `text/markdown`).
- **Kopiowanie jednym dotknięciem:** każdy wiersz `ReadableInfoRow` i kafelek metryki kopiuje wartość do schowka z potwierdzeniem Snackbar/Toast.
- **Minimalne uprawnienia:** brak uprawnienia `INTERNET`; uprawnienia `ACCESS_FINE_LOCATION` (SSID Wi-Fi) oraz `READ_PHONE_STATE` (typ sieci 5G/LTE na Androidzie 11+) są proszone **wyłącznie na wyraźne żądanie użytkownika** wewnątrz ekranu Sieć.
