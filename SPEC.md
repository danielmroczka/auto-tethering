# SPEC.md — Analiza projektu `auto-tethering` i wsparcia dla Android 13+ (API 33+)

## 1. Streszczenie wykonawcze (Werdykt)

> **Czy samo podniesienie SDK (z API 27 do API 33) pozwala używać tego programu na Android 13?**
>
> **NIE.** Aplikacja skompiluje się i uruchomi na Android 13 (API 33), przejdzie testy jednostkowe i wyświetli interfejs, **ale jej główna funkcja — automatyczne włączanie i wyłączanie systemowego hotspotu WiFi — przestaje działać dla zwykłej aplikacji bez uprawnień systemowych/root/Shizuku.**

- **Najwyższa wersja Androida, na której obecna implementacja może działać w pełni poprawnie (bez root/Shizuku/uprawnień systemowych):**
  - **Android 10 (API 29)** — ostatnia wersja, w której u części producentów i przy `WRITE_SETTINGS` działała jeszcze refleksja na `ConnectivityManager.startTethering()` / `stopTethering()` oraz stare API WiFi AP (z zastrzeżeniem, że `wifiManager.setWifiEnabled()` było już blokowane dla `targetSdk >= 29`).
  - **Android 8.1 (API 27)** — **najwyższa w pełni przewidywalna i bezproblemowa wersja** zgodna z oryginalnym `maxSdkVersion 27`, zanim Google wprowadziło ograniczenia Non-SDK Interfaces (Android 9), blokadę `setWifiEnabled()` (Android 10) i przeniosło tethering do modułu Mainline (Android 11).
- **Android 11 (API 30) to twardy próg przełamania.** Od tej wersji zarządzanie hotspotem systemowym przeniesiono do `android.net.TetheringManager`, który wymaga uprawnienia **`android.permission.TETHER_PRIVILEGED`** (`signature|privileged` — niedostępnego dla zwykłych aplikacji z Google Play ani sideloadowanych APK).

---

## 2. Macierz kompatybilności (API 19 → API 35)

| Wersja Androida | API | Włączanie/wyłączanie WiFi Tethering | Kontrola WiFi (`setWifiEnabled`) | Dane mobilne (`setMobileDataEnabled`) | Bluetooth (`enable`/`disable`) | Wykrywanie `BOOT_COMPLETED` / `CONNECTIVITY_CHANGE` | Status aplikacji (bez root/Shizuku) |
|---|---|---|---|---|---|---|---|
| 4.4 – 7.1 | 19–25 | ✅ Refleksja `WifiManager.setWifiApEnabled` | ✅ Działa | ❌ Blokada od API 21 | ✅ Działa | ✅ Działa | **Pełne wsparcie** (poza danymi mobilnymi od API 21) |
| **8.0 – 8.1** | **26–27** | ✅ `OreoWiFiManager` + `DexMaker` + `WRITE_SETTINGS` | ✅ Działa | ❌ Nie działa | ✅ Działa | ⚠️ `CONNECTIVITY_CHANGE` w manifeście nie działa | **Pełne wsparcie dla WiFi tetheringu** |
| 9 (Pie) | 28 | ⚠️ Ostrzeżenia Hidden API (greylist), zwykle działa z `WRITE_SETTINGS` | ✅ Działa | ❌ Nie działa | ✅ Działa | ⚠️ j.w. | **Działa z ograniczeniami** |
| **10 (Q)** | **29** | ⚠️ Częściowo działa z `WRITE_SETTINGS` (zależnie od producenta) | ❌ Zablokowane dla `targetSdk >= 29` | ❌ Nie działa | ✅ Działa | ⚠️ j.w. + `ACCESS_BACKGROUND_LOCATION` | **Ostatnia wersja z szansą na działanie obecnego kodu** |
| **11 (R)** | **30** | ❌ **Zablokowane** (`TETHER_PRIVILEGED`) | ❌ Zablokowane | ❌ Nie działa | ✅ Działa | ⚠️ j.w. + Hidden API blokuje `isWifiApEnabled` | **Rdzeń aplikacji nie działa bez root/Shizuku** |
| 12 (S) | 31–32 | ❌ Zablokowane (`TETHER_PRIVILEGED`) | ❌ Zablokowane | ❌ Nie działa | ⚠️ Wymaga `BLUETOOTH_CONNECT` | ❌ Ograniczenia FGS z tła i `SCHEDULE_EXACT_ALARM` | **Nie działa bez root/Shizuku** |
| **13 (Tiramisu)** | **33** | ❌ Zablokowane (`TETHER_PRIVILEGED`) | ❌ Zablokowane | ❌ Nie działa | ❌ `enable()`/`disable()` zawsze zwracają `false` | ❌ Wymaga `POST_NOTIFICATIONS` | **Nie działa bez root/Shizuku** |
| 14 (UPS) | 34 | ❌ Zablokowane (`TETHER_PRIVILEGED`) | ❌ Zablokowane | ❌ Nie działa | ❌ Zablokowane | ❌ Wymaga `foregroundServiceType`, read-only DCL dla `DexMaker` | **Nie działa (dodatkowo crash `DexMaker`)** |
| 15–16 | 35–36 | ❌ Zablokowane (`TETHER_PRIVILEGED`) | ❌ Zablokowane | ❌ Nie działa | ❌ Zablokowane | ❌ Jeszcze ostrzejsze limity FGS | **Nie działa bez root/Shizuku** |

---

## 3. Głęboka analiza techniczna obecnego kodu

### 3.1. Mechanizm zarządzania WiFi Tetheringiem (krytyczny bloker)
- Pliki:
  - `ServiceHelper.java` (linie 56–70, 97–101, 141–177, 207–217)
  - `OreoWiFiManager.java` (linie 16–80)
  - `CallbackMaker.java` (linie 22–139)

Jak to działa obecnie:
1. **API < 26:** refleksja na `WifiManager.setWifiApEnabled(WifiConfiguration, boolean)` (`ServiceHelper.java:148`).
2. **API >= 26:** `OreoWiFiManager` wywołuje przez refleksję ukryte metody:
   - `ConnectivityManager.startTethering(int, boolean, OnStartTetheringCallback, Handler)` (`OreoWiFiManager.java:53`)
   - `ConnectivityManager.stopTethering(int)` (`OreoWiFiManager.java:70`)
   - Do utworzenia instancji abstrakcyjnej klasy `android.net.ConnectivityManager$OnStartTetheringCallback` używana jest biblioteka **DexMaker** (`CallbackMaker.java:43–77`), która generuje plik `.dex` w `mContext.getCodeCacheDir()` i ładuje go dynamicznie.
3. **Odczyt stanu i konfiguracji:**
   - `isTetheringWiFi()` używa refleksji na `WifiManager.isWifiApEnabled()` (`ServiceHelper.java:58`).
   - `getWifiApConfiguration()` używa refleksji na `WifiManager.getWifiApConfiguration()` (`ServiceHelper.java:209`).

**Problemy na Android 11–14+:**
1. **`TETHER_PRIVILEGED`:** W Androidzie 11+ `startTethering`/`stopTethering` w `TetheringManager` wymagają uprawnienia systemowego. Zwykłe `WRITE_SETTINGS` nie wystarcza.
2. **Bug w `CallbackMaker.java`:** Metody `generateCallbackMethod` dla `onTetheringStarted` / `onTetheringStopped` są zakomentowane (linie 60–63 `// TODO: Not working`), więc callbacki nie wywołują się w praktyce — aplikacja nie dostaje realnej informacji zwrotnej o sukcesie lub błędzie uruchomienia hotspotu.
3. **Blokada DCL w Android 14 (API 34):** `DexMaker` zapisuje plik `.dex` w `codeCacheDir` jako zapisywalny. Android 14+ rzuca `SecurityException: Writable dex file is not allowed` przy dynamicznym ładowaniu plików z uprawnieniem zapisu.
4. **Ukryte API (`Non-SDK interfaces`):** `isWifiApEnabled()` i `getWifiApConfiguration()` są na liście ograniczeń — od Androida 11+ dla `targetSdk >= 30` wywołania refleksji mogą rzucać `NoSuchMethodException` lub zwracać błąd.
5. **Usunięcie `WifiConfiguration` dla SoftAP:** W Androidzie 11+ zastąpiono je `SoftApConfiguration` (`@SystemApi`).

### 3.2. Wyłączanie/włączanie zwykłego WiFi
- Plik: `ServiceHelper.java` (linie 143, 338)
- `wifiManager.setWifiEnabled(false/true)` — **zablokowane od Android 10 (API 29)** dla aplikacji z `targetSdk >= 29` (zwraca `false`). Alternatywą w UI jest `Settings.Panel.ACTION_WIFI`.

### 3.3. Zarządzanie danymi mobilnymi
- Plik: `ServiceHelper.java` (linie 186–205)
- Kod już ma zabezpieczenie `if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) return;`.
- Od Android 5.0 (API 21) włączanie/wyłączanie danych mobilnych wymaga uprawnienia `MODIFY_PHONE_STATE` (system/root).

### 3.4. Bluetooth
- Pliki: `ServiceHelper.java` (linie 298–334), `TetheringService.java` (linia 881)
- `BluetoothAdapter.enable()` i `BluetoothAdapter.disable()` są **wyłączone od Android 13 (API 33)** dla `targetSdk >= 33` (zawsze zwracają `false`).
- `getBondedDevices()` na Android 12+ wymaga runtime permission `BLUETOOTH_CONNECT`.
- Metoda `setBlockingBluetoothStatus()` (linie 309–316) kręci się w pętli z `currentThreadTimeMillis()` i na API 33+ nigdy nie osiągnie żądanego stanu, jeśli BT jest wyłączony.

### 3.5. Broadcasty w tle i AlarmManager
- `AndroidManifest.xml`: `NetworkConnectionReceiver` nasłuchuje `android.net.conn.CONNECTIVITY_CHANGE` — **ignorowane dla statycznych odbiorców od Android 8.0 (API 26)**. Należy używać `ConnectivityManager.NetworkCallback`.
- `BootCompletedReceiver.java` (linia 47): wywołuje `alarmManager.setExactAndAllowWhileIdle(...)` — dla `targetSdk >= 31/33` wymaga uprawnienia `SCHEDULE_EXACT_ALARM` lub `USE_EXACT_ALARM` (inaczej rzuca `SecurityException` na Android 12+/13+).
- `ChargeBroadcastReceiver.java` (linia 44) i `BootCompletedReceiver.java` (linia 35): wywołują `startForegroundService()` — na Android 12+ startowanie FGS z tła podlega ograniczeniom (`ForegroundServiceStartNotAllowedException`), choć `BOOT_COMPLETED` jest wyjątkiem.
- Na Android 14+ `TetheringService` musi deklarować `android:foregroundServiceType` (np. `connectedDevice` lub `specialUse`).

### 3.6. Geolokalizacja i przestarzałe HTTP
- Plik: `GoogleGeoLocationProvider.java`
- Używa wycofanej biblioteki `org.apache.http.*` (`useLibrary 'org.apache.http.legacy'`). Należy zastąpić ją `HttpURLConnection` lub `OkHttp`.
- Odczyt komórek sieci komórkowej w tle na Android 10+ wymaga `ACCESS_BACKGROUND_LOCATION`.

### 3.7. `ActivityManager.getRunningServices`
- Plik: `ServiceHelper.java` (linia 286)
- Metoda `getRunningServices()` jest deprecated od API 26 (zwraca tylko własne serwisy aplikacji; lepiej użyć statycznego flagowania stanu lub `ServiceConnection` / `StateFlow` / `LiveData`).

### 3.8. Pozostałe kwestie
- Brak pliku `api.key` (używany do `GOOGLE_API_KEY` w `BuildConfig`).
- `google-services.json` powinien być zweryfikowany w konsoli Firebase pod kątem **Firebase Crashlytics** (zastępującego wyłączony Fabric).
- Testy instrumentalne (`androidTest`) korzystają z przestarzałego `androidx.test.InstrumentationRegistry` (warto zmigrować do `ApplicationProvider` / `InstrumentationRegistry` z `androidx.test.platform.app`).

---

## 4. Możliwe drogi rozwoju na Android 13+ (Opcje architektoniczne)

Aby aplikacja realnie zarządzała WiFi tetheringiem na Android 13, 14 i nowszych, musisz wybrać jedną z poniższych strategii:

### Opcja A — **Shizuku** (Rekomendowana dla użytkowników bez roota)
- Aplikacja integruje się z [Shizuku](https://shizuku.rikka.app/), które udostępnia uprawnienia powłoki ADB (`shell`, UID 2000) z uprawnieniem `TETHER_PRIVILEGED` (na większości urządzeń Android 11–15).
- **Zalety:**
  - Nie wymaga roota.
  - Pozwala uruchomić prawdziwy systemowy hotspot WiFi oraz odczytywać jego stan na Android 13–15.
  - Może też włączać/wyłączać WiFi, Bluetooth i dane mobilne (przez `svc wifi`, `svc data`, `cmd connectivity` / `TetheringManager`).
- **Wady:**
  - Wymaga od użytkownika jednorazowej aktywacji Shizuku (np. przez Wireless Debugging po restarcie telefonu).
  - Nie nadaje się jako „100% plug-and-play” dla nietechnicznych użytkowników z Google Play.

### Opcja B — **Root (libsu / `su` shell)** (Największa niezawodność)
- Wykorzystanie uprawnień roota do wywołania `TetheringManager` (lub `svc wifi` / `svc data` / `cmd wifi start-softap`).
- **Zalety:**
  - Pełna kontrola: WiFi hotspot, WiFi, dane mobilne, Bluetooth, start po boocie bez ręcznej aktywacji.
- **Wady:**
  - Wymaga zrootowanego urządzenia (wąska grupa odbiorców).

### Opcja C — **`WifiManager.startLocalOnlyHotspot()`** (Oficjalne API Google, bez roota)
- Dostępne od Android 8.0 (API 26) bez uprawnień systemowych.
- **Wady (dyskwalfikujące dla głównego celu aplikacji):**
  - Tworzy hotspot **bez dostępu do internetu** (brak współdzielenia danych mobilnych).
  - System wymusza losowy SSID i hasło.
  - Działa tylko wtedy, gdy aplikacja jest na pierwszym planie / utrzymuje rezerwację.

### Opcja D — **Asystent / Automatyzacja półautomatyczna (Google Play compliant)**
- Zamiast uruchamiać hotspot wprost, aplikacja:
  - Wykrywa wyzwalacze (ładowarka, Bluetooth, harmonogram).
  - Wysyła powiadomienie lub otwiera ekran ustawień (`android.settings.TETHER_SETTINGS`).
- **Zalety:** 100% zgodności z polityką Google Play na Android 13–16.
- **Wady:** Użytkownik musi ręcznie kliknąć przełącznik.

### Opcja E — **Dedykowana wersja „Legacy” dla starszych urządzeń (Android 8.1 / 10)**
- Jeśli celem jest wyłącznie stary telefon pełniący rolę routera samochodowego/domowego (Android 8.1 lub 10), obecna architektura może być utrzymywana dla API ≤ 29 bez konieczności Shizuku/roota.

---

## 5. Rekomendowany plan działań

1. **Rozdzielenie warstwy sterowania tetheringiem (strategia / interfejs `TetheringBackend`):**
   - `LegacyTetheringBackend` (API 19–29): obecna refleksja (`setWifiApEnabled` / `OreoWiFiManager`).
   - `ShizukuTetheringBackend` (API 30+): wywołanie `TetheringManager` / komend systemowych przez Shizuku.
   - `RootTetheringBackend` (API 30+, opcjonalnie): przez `libsu`.
   - `FallbackNotificationBackend`: otwarcie `Settings.ACTION_TETHER_SETTINGS`, jeśli brak uprawnień.
2. **Poprawki kompatybilności z Android 12–14:**
   - Dodanie `SCHEDULE_EXACT_ALARM` (lub zamiana `setExactAndAllowWhileIdle` na `setAndAllowWhileIdle` / `WorkManager` w `BootCompletedReceiver`).
   - Usunięcie `CONNECTIVITY_CHANGE` z manifestu i użycie `ConnectivityManager.registerDefaultNetworkCallback()`.
   - Dodanie `android:foregroundServiceType` w `AndroidManifest.xml` (przed przejściem na `targetSdk 34`).
   - Usunięcie `DexMaker` na Android 14+ (lub oznaczenie pliku `.dex` jako read-only `setReadOnly()`).
   - Obsługa przypadku, gdy `BluetoothAdapter.enable()`/`disable()` zwraca `false` na Android 13+.
   - Zastąpienie `org.apache.http.*` w `GoogleGeoLocationProvider.java` przez `HttpURLConnection` / `OkHttp`.
3. **Nowszy toolchain:**
   - Obecnie na branchu `ver_0.1.0` projekt buduje się i przechodzi testy jednostkowe na **AGP 8.1.4 + Gradle 8.2 + JDK 17 + Firebase Crashlytics**.
   - Można opcjonalnie podnieść AGP do **8.7.x** + Gradle **8.9**, przygotowując się do `compileSdk 34`/`35`.

---

## 6. Stan zmian na branchu `ver_0.1.0`

W ramach bieżącej sesji wykonano już:
- Migrację `compileSdk` / `targetSdk` z `27` → `33` (`minSdk` → `19`, usunięto `maxSdkVersion 27`).
- Usunięcie `jcenter()` i wyłączonego pluginu `io.fabric` (Fabric Crashlytics).
- Zastąpienie Fabric Crashlytics przez **Firebase Crashlytics** (BoM `32.7.0`).
- Migrację `com.android.support.*` → **AndroidX**.
- Aktualizację `PendingIntent` o `FLAG_IMMUTABLE` dla API 23+/31+.
- Dodanie uprawnień `FOREGROUND_SERVICE`, `BLUETOOTH_CONNECT`, `POST_NOTIFICATIONS` oraz `android:exported` w `AndroidManifest.xml`.
- Żądanie `BLUETOOTH_CONNECT` (API 31+) i `POST_NOTIFICATIONS` (API 33+) w `StartActivity.java`.
- Konfigurację **Gradle Wrapper 8.2** oraz **GitHub Actions CI** (`.github/workflows/android-ci.yml`) i usunięcie `.travis.yml` / `azure-pipelines.yml`.
- Naprawę testów jednostkowych pod Robolectric 4.10.3 (`@Config(sdk = 28)` i `RuntimeEnvironment.getApplication()`).
- Poprawę literówek w `strings.xml` i `README.md`.
- Weryfikację lokalną z JDK 17: **`./gradlew assembleDebug testDebugUnitTest --no-daemon` → `BUILD SUCCESSFUL`**.

---

## 7. Project Requirements (Wymagania projektowe)

- **Language policy:** All source files, code comments, commit messages, resource strings, and project documentation (including Markdown files) **must always be written in English**.

