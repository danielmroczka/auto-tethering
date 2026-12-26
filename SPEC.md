# Auto WiFi Tethering — Functional Specification

## 1. Overview

**Auto WiFi Tethering** (`com.labs.dm.auto_tethering`) is an Android application designed to turn an Android device into an automated WiFi hotspot / router without requiring root privileges.

- **Minimum SDK:** Android 8.0 (API 26)
- **Target / Compile SDK:** Android 13 (API 33)
- **Privileged Mode (API 30+):** Rootless integration via **Shizuku** (`moe.shizuku.privileged.api`)
- **Crash Reporting:** Firebase Crashlytics
- **TODO:** _Add product vision, target audience, and release goals._

---

## 2. Core Functionalities

### 2.1. WiFi Tethering Control
- Enable and disable the portable WiFi hotspot automatically or manually.
- Monitor current hotspot state and reflect it in the foreground notification and home screen widget.
- Backend selection strategy (`TetheringBackendFactory`):
  - **API 26–29:** `LegacyTetheringBackend` (`OreoWiFiManager` reflection).
  - **API 30+ (Shizuku active & permitted):** `ShizukuTetheringBackend` (ADB shell UID 2000 commands, no root required).
  - **API 30+ (Shizuku unavailable):** `FallbackTetheringBackend` (opens system `TETHER_SETTINGS`).
- **TODO:** _Describe custom SSID/password profile management (`WiFiTethering` table)._

### 2.2. Startup & Permissions Flow (`StartActivity`)
- Verifies `WRITE_SETTINGS` permission (opens `Settings.ACTION_MANAGE_WRITE_SETTINGS`).
- Requests runtime permissions:
  - `ACCESS_COARSE_LOCATION`
  - `ACCESS_FINE_LOCATION`
  - `READ_PHONE_STATE`
  - `BLUETOOTH_CONNECT` (Android 12+ / API 31+)
  - `POST_NOTIFICATIONS` (Android 13+ / API 33+)
- On Android 11+ (API 30+), checks Shizuku status:
  - Prompts to install Shizuku from Google Play if missing.
  - Requests Shizuku permission automatically if running but unauthorized.
- Proceeds to `MainActivity` once checks complete.

### 2.3. Background Service (`TetheringService`)
- Runs as a persistent foreground service with notification channels (`Normal Notification`, `Not intrusive Notification`).
- Displays live status and quick-action buttons in the notification:
  - `Turn ON` / `Turn OFF` / `Service ON`
  - `Resume` (when deactivated on idle)
  - `Unlock` (when data usage limit is exceeded)
  - `Exit`
- Optionally keeps the service running in the background after starting tethering.
- Optionally restores previous network state when stopping the service.
- **TODO:** _Document exact state machine transitions (`Status` enum in `TetheringService`)._

### 2.4. Automated Triggers
- **Device Boot (`BootCompletedReceiver`):** starts `TetheringService` immediately or after a configured delay (`AlarmManager`).
- **Power / USB Charger (`ChargeBroadcastReceiver`):** activates/deactivates tethering and internet when USB or AC charger is connected or disconnected.
- **Bluetooth (`BluetoothBroadcastReceiver`):** activates/deactivates tethering when paired Bluetooth devices connect or disconnect.
- **Cellular Tower Coverage (`RegisterCellularListenerHelper` / `GoogleGeoLocationProvider`):** activates/deactivates tethering based on configured cell IDs (`LAC`/`CID`/`MCC`/`MNC`).
- **Time Scheduler (`ScheduleActivity` / `Cron`):** turns tethering and internet off/on on scheduled days and time windows.
- **WiFi Block List (`RegisterWiFiBlockListenerHelper`):** _(TODO: fill in details based on usage requirements)._

### 2.5. Safety, Limits & Restrictions
- **SIM Card Whitelist (`SimCardListActivity`):** allows tethering only when an approved SIM card is inserted.
  - _Note:_ On Android 10+ (API 29+), `getSimSerialNumber()` throws `SecurityException` for non-privileged apps and is safely caught.
- **Roaming Protection:** disables service during national or international roaming based on user settings.
- **Idle Timeout (`RegisterIdleListenerHelper`):** turns off WiFi tethering and/or internet connection after a configured period of client inactivity.
- **Data Usage Limit (`DataUsageTimerTask`):** monitors mobile Rx/Tx bytes via `TrafficStats` and suspends tethering once the configured limit is reached.
- **Battery Temperature Limit (`RegisterBatteryTemperatureListenerHelper`):** turns off tethering if battery temperature exceeds threshold and restores it once cooled down.

### 2.6. Home Screen Widget (`TetheringWidgetProvider`, `WidgetService`, `ConfigurationActivity`)
- Displays ON/OFF tethering state.
- Single tap toggles tethering (and optionally starts the service / mobile data).
- Double tap opens `ConfigurationActivity` in edit mode.
- Cleans up widget preferences on deletion.

### 2.7. Utilities & Administration
- **In-App Logs (`LogActivity` / `MyLog`):** displays buffered debug/info/warn/error entries.
- **About Screen (`AboutActivity`):** displays app version, author, and links.
- **Reset Settings (`MainActivity`):** clears `SharedPreferences` and SQLite tables, then restarts the app.

---

## 3. Data Model (`DBManager`)

SQLite tables managed by `DBManager`:
- `WiFiTethering` — saved hotspot SSID/configuration profiles.
- `SimCard` — whitelisted SIM card serial numbers and labels.
- `Bluetooth` — configured Bluetooth trigger devices.
- `Cellular` / `CellGroup` — cellular tower trigger rules and coordinates.
- `Cron` — scheduled ON/OFF rules.

**TODO:** _Document schema fields and retention/backup expectations._

---

## 4. Screens & Components

| Component | Type | Purpose |
|---|---|---|
| `StartActivity` | Activity (exported) | Permission & Shizuku onboarding launcher |
| `MainActivity` | Activity | Main settings screen & service control |
| `AboutActivity` | Activity | App version & author info |
| `ScheduleActivity` | Activity | Time scheduler configuration |
| `SimCardListActivity` | Activity | SIM card whitelist management |
| `ConfigurationActivity` | Activity (exported) | Home screen widget configuration |
| `LogActivity` | Activity | In-app diagnostic log viewer |
| `TetheringService` | Service | Core foreground automation engine |
| `WidgetService` | IntentService | Handles widget click actions |

---

## 5. Known Platform Constraints (Android 10–13+)

- **WiFi Tethering:** Requires `TETHER_PRIVILEGED` on API 30+; handled via **Shizuku** (no root) or falls back to system `TETHER_SETTINGS`.
- **Mobile Data Toggle:** Blocked for standard apps since API 21; requires Shizuku (`svc data`) or root.
- **WiFi Toggle (`setWifiEnabled`):** Blocked for `targetSdk >= 29`; requires Shizuku (`svc wifi`).
- **Bluetooth Toggle (`enable`/`disable`):** Blocked for `targetSdk >= 33`; requires Shizuku (`svc bluetooth`).
- **SIM Serial Number (`getSimSerialNumber`):** Blocked for non-privileged apps since API 29.
- **Background `CONNECTIVITY_CHANGE`:** Ignored for manifest receivers since API 26.
- **Exact Alarms:** Subject to `canScheduleExactAlarms()` on API 31+.

---

## 6. Non-Functional Requirements

- **No-Root Requirement:** The application must operate without requiring device root access.
- **Testing:** See [TESTING.md](TESTING.md) for the unit, integration, and functional testing strategy.
- **TODO:** _Add release versioning, signing, and store publishing requirements._
