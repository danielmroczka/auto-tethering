# Testing Strategy

This document defines the unit, integration, and functional testing strategy for **Auto WiFi Tethering**.

## 1. Test Pyramid

| Layer | Tools | Scope | Target Runtime |
|---|---|---|---|
| **Unit Tests** (`src/test`) | JUnit 4, Mockito 4, Robolectric 4 | Pure logic, DBManager, `Utils`, `TetheringBackendFactory`, `LegacyTetheringBackend`, `FallbackTetheringBackend`, `DataUsageTimerTask`, `ServiceAction` | JVM (fast, runs in CI on every push/PR) |
| **Integration Tests** (`src/androidTest`) | AndroidX Test (`Runner`, `Rules`, `Ext:JUnit`), Espresso | `Activity` startup, `Service` lifecycle, `SharedPreferences` + SQLite persistence, permission flows, `BroadcastReceiver` dispatch | Emulator (API 26 / 30 / 33) |
| **Functional / E2E Tests** | Manual checklist + `adb` / Shizuku | Real WiFi hotspot toggle, Bluetooth/charger triggers, SIM whitelist, scheduler, data usage limit, battery temperature cutoff | Physical device (with and without Shizuku) |

## 2. Running Tests

### Unit Tests (Local & CI)
```bash
./gradlew testDebugUnitTest --no-daemon
```
HTML report: `auto-tethering-app/build/reports/tests/testDebugUnitTest/index.html`

### Instrumented Integration & UI Tests (Emulator / Device)
Run the full reliable local suite (31 tests covering E2E service/DB/broadcast scenarios, Espresso UI flows, and activation sources):
```bash
# Linux / macOS
./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.labs.dm.auto_tethering.TetheringScenariosE2ETest,com.labs.dm.auto_tethering.UiFlowsEspressoTest,com.labs.dm.auto_tethering.ActivationSourcesIntegrationTest,com.labs.dm.auto_tethering.AppFlowsIntegrationTest \
  --no-daemon

# Windows (PowerShell)
.\gradlew.bat connectedDebugAndroidTest `
  "-Pandroid.testInstrumentationRunnerArguments.class=com.labs.dm.auto_tethering.TetheringScenariosE2ETest,com.labs.dm.auto_tethering.UiFlowsEspressoTest,com.labs.dm.auto_tethering.ActivationSourcesIntegrationTest,com.labs.dm.auto_tethering.AppFlowsIntegrationTest" `
  --no-daemon
```
Requires a booted Android emulator (recommended: API 29 / Android 10) or connected physical device with USB debugging enabled. HTML report: `auto-tethering-app/build/reports/androidTests/connected/debug/index.html`.

### UI Smoke Test via `adb` + `monkey`
```bash
adb logcat -c
adb shell monkey -p com.labs.dm.auto_tethering --pct-syskeys 0 --pct-anyevent 0 -v 100
adb logcat -d -s AndroidRuntime:E
```

## 3. Recommended Test Matrix

| Environment | API Level | What to Verify |
|---|---|---|
| Emulator (Standard) | API 26–29 | `LegacyTetheringBackend` selection, UI navigation, DB persistence, `StartActivity` -> `MainActivity` flow |
| Emulator (Standard) | API 30–33 | `FallbackTetheringBackend` selection, `POST_NOTIFICATIONS` / `BLUETOOTH_CONNECT` runtime permissions, `getSimSerialNumber()` `SecurityException` handling, `Toast.getView()` null safety, `HttpURLConnection` geolocation |
| Physical Device (No Root, Shizuku ON) | API 30–33+ | `ShizukuTetheringBackend` selection, real SoftAP start/stop, WiFi/data/Bluetooth shell toggling |
| Physical Device (No Root, Shizuku OFF) | API 30–33+ | Graceful fallback to `TETHER_SETTINGS`, clear user toast, zero crashes |

## 4. Functional Test Checklist

- [ ] App launches cleanly from `StartActivity` and transitions to `MainActivity` after permissions are granted.
- [ ] Service starts and displays persistent foreground notification with action buttons (`Turn ON/OFF`, `Exit`).
- [ ] Charger / USB connection trigger activates and deactivates service as configured.
- [ ] Bluetooth trigger responds to ACL connect/disconnect without crashing on API 33+.
- [ ] Time scheduler turns tethering off/on according to configured schedule.
- [ ] Adding/removing cellular tower triggers works without `ClassNotFoundException` (`HttpURLConnection`).
- [ ] SIM card whitelist screen handles missing `getSimSerialNumber()` gracefully on API 29+.
- [ ] Home screen widget updates state and handles single/double tap actions.
- [ ] `AboutActivity`, `ScheduleActivity`, `SimCardListActivity`, and `LogActivity` open and close without leaks.
- [ ] App reset clears preferences and database and restarts cleanly.
