# Auto WiFi Tethering [![Android CI](https://github.com/danielmroczka/auto-tethering/actions/workflows/android-ci.yml/badge.svg)](https://github.com/danielmroczka/auto-tethering/actions/workflows/android-ci.yml) [![Codacy Badge](https://api.codacy.com/project/badge/Grade/40f928c9b3444e5c9b5035a3e8a6f56e)](https://www.codacy.com/app/daniel-mroczka/auto-tethering?utm_source=github.com&amp;utm_medium=referral&amp;utm_content=danielmroczka/auto-tethering&amp;utm_campaign=Badge_Grade)
![App Logo](https://lh3.googleusercontent.com/GwGTGX5OuwMvOlg10Vemwk6x_Pd8EKsbpy-x9pV-t-EI29FCdFXzUH5PV64b2HRVtNCh=h80) 

The intention to create this project is a need to use android phone as a 3G Router. 
Phone is connected through 3G/4G/LTE connection to internet and shares connection using tethering functionality. 
Application triggers just after boot has been completed and switching on 3G connection and switch on tethering.
In this way phone is working as router just after switched it on without any additional support from user side.

Min. required Android version: 2.3 (less features but more devices supported). Rooting phone is not required.

Some of the implemented features:
- [x] starts immediately after operating system boot (you don't have to switch on tethering and internet connection manually on your mobile phone)
- [x] scheduler - you can define when your router will be switched off (i.e. during the night to save energy)
- [x] if no one is using the router for a configured time, internet connection and tethering can be switched off
- [x] SIM card whitelist - you may define for which SIM card you want to enable these features (for other SIM cards the service will be disabled to protect you from additional costs)
- [x] checks permanently if your internet connection is active and reconnects if it has been lost
- [x] option to disable while roaming (National and International)
- [x] change status notifications
- [x] android widget 
- [x] notification status informs about current working mode and enables buttons to change it

Features still under development:
- [x] tethering activation on Bluetooth connection (possibility to configure up to 3 devices)
- [x] tethering activation on USB or AC charger connection
- [x] controls data usage and deactivates tethering once the limit is exceeded
- [x] monitors battery temperature and suspends tethering if the limit is exceeded
- [x] activate/deactivate tethering on configured cellular networks
- [x] stores up to 10 WiFi tethering settings and selects one as default

## Usage
Signing apk needs to set credentials in local file gradle.properties (expected location in folder ~/.gradle) and add following settings:
```
RELEASE_STORE_FILE={path to your keystore}
RELEASE_STORE_PASSWORD=*****
RELEASE_KEY_ALIAS=*****
RELEASE_KEY_PASSWORD=*****
```
Build app (Linux/macOS): `./gradlew assembleDebug testDebugUnitTest --no-daemon`

Build app (Windows): `.\gradlew.bat assembleDebug testDebugUnitTest --no-daemon`

See [SPEC.md](SPEC.md), [TESTING.md](TESTING.md), and [AGENTS.md](AGENTS.md) for functional specification, testing strategy, and repository guidelines.

Example of [gradle.properties](https://gist.github.com/danielmroczka/b93eb61e4583c21da2a3) and [local.properties](https://gist.github.com/danielmroczka/246afe588f1841f6ffef) templates.

More about signing apk files you may find [here](https://developer.android.com/studio/publish/app-signing).

Application is using [OpenCellID API](https://opencellid.org/) and therefore it requires to create account and provide API_KEY.
Once you get a key you need to create a file in the root folder of the project [api.key](https://gist.github.com/danielmroczka/e9eaf9baf821eb5ad180913485018c6d) and add line OPEN_CELL_ID_API_KEY=<your key>
Otherwise the application cannot retrieve cellular tower location.

## Google Play app
You may install the built application here: [Auto WiFi Tethering](https://play.google.com/store/apps/details?id=com.labs.dm.auto_tethering)
