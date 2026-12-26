# Release Process (`RELEASE.md`)

This document describes the steps to prepare, build, verify, and publish a new release of **Auto WiFi Tethering**.

## 1. Prerequisites
- **JDK 17** installed (`JAVA_HOME` configured).
- **Android SDK** installed (`ANDROID_HOME` configured).
- **GitHub CLI (`gh`)** authenticated (`gh auth status`).
- Local `api.key` containing `OPEN_CELL_ID_API_KEY=<your_key>` (not committed to Git).
- *(Optional, for signed release APKs)* Signing credentials in `~/.gradle/gradle.properties`:
  ```properties
  RELEASE_STORE_FILE=my-release-key.jks
  RELEASE_STORE_PASSWORD=*****
  RELEASE_KEY_ALIAS=*****
  RELEASE_KEY_PASSWORD=*****
  ```

## 2. Bump Version
Update `VERSION_CODE` in `auto-tethering-app/build.gradle`:
```groovy
def VERSION_CODE = <next_number>
```
`versionName` is generated automatically as `"0.0." + VERSION_CODE`.

## 3. Build & Verify
Run the full check locally using the Gradle Wrapper:
```bash
# Linux / macOS
./gradlew assembleDebug assembleRelease testDebugUnitTest --no-daemon

# Windows
.\gradlew.bat assembleDebug assembleRelease testDebugUnitTest --no-daemon
```
Confirm the generated APKs exist:
- Debug: `auto-tethering-app/build/outputs/apk/debug/auto-tethering-app-debug.apk`
- Release: `auto-tethering-app/build/outputs/apk/release/auto-tethering-app-release*.apk`

## 4. Commit, Merge & Push
1. Commit the version bump and changelog/doc updates on `dev`:
   ```bash
   git add -A
   git commit -m "Bump version to 0.0.<next_number>"
   git push origin dev
   ```
2. Merge `dev` into `master` and push:
   ```bash
   git checkout master
   git merge --ff-only dev
   git push origin master
   git checkout dev
   ```
3. Wait for the **Android CI** GitHub Actions workflow to turn green.

## 5. Publish GitHub Release
Create the release and attach both the **debug** and **release** APKs:
```bash
gh release create v0.0.<next_number> \
  auto-tethering-app/build/outputs/apk/debug/auto-tethering-app-debug.apk \
  auto-tethering-app/build/outputs/apk/release/auto-tethering-app-release*.apk \
  --target master \
  --title "v0.0.<next_number> — Android 10 (API 29) Support" \
  --notes-file RELEASE_NOTES.md
```
Note in the release notes that Android 7–10 builds cannot be published to Google Play due to `targetSdk` policy and Android 11+ OS restrictions on non-privileged tethering.
