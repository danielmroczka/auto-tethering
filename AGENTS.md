# AGENTS.md — Repository & Engineering Guidelines

## Language Policy
- **English only:** All source files, code comments, commit messages, resource strings, and documentation (including Markdown files) **must always be written in English**.

## Build & Test Commands
Use the Gradle Wrapper (cross-platform: `./gradlew` on Linux/macOS, `.\gradlew.bat` on Windows).

- **Build debug APK & run unit tests:**
  ```bash
  ./gradlew assembleDebug testDebugUnitTest --no-daemon
  ```
- **Run unit tests only:**
  ```bash
  ./gradlew testDebugUnitTest --no-daemon
  ```
- **Compile instrumented integration tests:**
  ```bash
  ./gradlew compileDebugAndroidTestJavaWithJavac --no-daemon
  ```
- **Run instrumented integration tests on a connected device/emulator:**
  ```bash
  ./gradlew connectedDebugAndroidTest --no-daemon
  ```

## Toolchain
- **JDK:** 17 (Temurin recommended)
- **Gradle:** 8.9 (via Gradle Wrapper)
- **Android Gradle Plugin:** 8.7.3
- **CI:** GitHub Actions (`.github/workflows/android-ci.yml`)

## Secrets & Local Files
- `api.key` is local-only (must not be committed). Expected key for cellular tower geolocation:
  ```properties
  OPEN_CELL_ID_API_KEY=<your_opencellid_key>
  ```

## Engineering Conventions
- **No-root requirement:** Features must operate without requiring device root access.
- **Author headers:** Do not keep or add third-party author attribution headers (`Created by ...` for external authors).
- **Android compatibility:**
  - Use `Utils.immutablePendingIntentFlags(baseFlags)` for all `PendingIntent` creation.
  - Guard `TelephonyManager.getSimSerialNumber()` against `SecurityException` on API 29+.
  - Guard `toast.getView()` against `null` on API 30+.
  - Use `java.net.HttpURLConnection` (do not reintroduce `org.apache.http.*`).
