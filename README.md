# CellShield

**Proactive Detection and Mitigation of Fake Base Stations in Cellular Networks**

CellShield is an Android research prototype for observing cellular-network information exposed by Android and presenting conservative anomaly indicators. It is designed to work without an account or a backend: observations and scan history are processed on the device.

> **Research status:** CellShield is not a validated fake-base-station detector. Android's public telephony APIs expose incomplete information and cannot, by themselves, prove that a base station is fake. The current scoring rules are weak indicators for research and interface validation only.

## What the app currently does

- Reads available GSM, WCDMA, LTE and NR cell information through Android telephony APIs.
- Filters stale cell records older than 60 seconds, unsupported technologies, malformed identities and unavailable signal values before scoring.
- Uses conservative heuristic rules with a capped indicator score of 0–2.
- Counts the 2G/LTE/NR coexistence indicator only when the visible higher-generation cell reports the same serving-network PLMN.
- Runs periodic observations through a user-started foreground service with an ongoing notification.
- Stores scan-session events and rate-limited anomaly observations in a local Room database.
- Exports selected history ranges as PDF or plain text.
- Shows visible cell details, serving-network information, and user-controlled response guidance.
- Requires no account and has no application INTERNET permission. Android app-data backup is disabled.

## What it does not claim to do

The current prototype does **not**:

- Confirm that a cell or base station is fake.
- Decode cellular control channels or inspect call/SMS contents.
- Reliably identify IMSI catchers from public Android APIs alone.
- Automatically block, disconnect from, or switch away from a base station.
- Toggle Airplane Mode, mobile data, or preferred radio technology on the user's behalf.
- Guarantee that the network is safe when no anomaly indicator is reported.

Response guidance opens Android settings for the user to make any radio changes manually. A VPN does not protect cellular voice, SMS, or radio signalling.

## Requirements

- Android Studio with Android SDK Platform 36 and Build Tools 36.0.0.
- JDK 17.
- Android 10 (API 29) or later.
- A physical Android device with cellular service for meaningful telephony observations.

The emulator can validate the UI and local database flows, but it is not a substitute for field measurements from a real cellular modem and network.

## Build and test

On Windows Git Bash:

```bash
git clone https://github.com/public0x/cellshield-app.git
cd cellshield-app
git switch feature/offline-first-no-auth
./gradlew.bat testDebugUnitTest
./gradlew.bat assembleDebug
./gradlew.bat assembleRelease
```

The release variant is unsigned unless a release signing configuration is supplied outside the repository. Never commit a signing keystore or its passwords.

On macOS/Linux:

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
./gradlew assembleRelease
```

The debug APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Install on a connected device with:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

GitHub Actions runs unit tests and assembles debug and unsigned release APKs on pushes and pull requests targeting `main` or `feature/offline-first-no-auth`.

## Project structure

| Path | Responsibility |
|---|---|
| `app/src/main/java/.../btsdetection` | Android telephony adapter, heuristic assessment, notifications and result broadcasting |
| `app/src/main/java/.../service` | Foreground scanning service and service-start policy |
| `app/src/main/java/.../data` | Room entities, database and history queries |
| `app/src/main/java/.../ui` | Compose dashboard, network observations, history and settings |
| `app/src/main/java/.../util` | Runtime permission handling |
| `app/src/test` | Pure heuristic scenarios and service-start policy tests |
| `docs` | Detection dataset rules, architecture and release-readiness notes |

See [docs/architecture.md](docs/architecture.md) for the runtime flow, component responsibilities and privacy boundary.

## Detection interpretation

The indicator score is **not** a probability, a confidence percentage, or a count of fake towers.

- **0:** no current weak-indicator rule fired on the usable observations.
- **1:** one weak indicator fired.
- **2:** multiple weak indicators fired; the score is capped at 2.

No usable cell observations means the assessment is **inconclusive**, not that the network is safe. Strong signal strength, roaming, operator differences, mixed radio technologies, and missing Android fields are not independently treated as evidence of a fake base station.

Synthetic regression scenarios test software behaviour only. They are not measurements from Malaysian mobile networks and are not evidence of detection performance. See [docs/detection-test-dataset.md](docs/detection-test-dataset.md).

## Privacy and permissions

CellShield requests location and phone-state permissions because Android gates access to cellular cell information behind these permissions. The app does not save a device location. Scan history is stored in the local Room database. The manifest does not request Internet access and disables Android app-data backup.

## Validation before any public release

Do not describe CellShield as production-ready or validated until it has been evaluated against:

1. Normal-network baselines across multiple devices, Android versions, carriers and locations.
2. Roaming, handover, weak-coverage and temporary 2G/3G/4G/5G transitions.
3. Authorised, controlled lab scenarios with independently documented ground truth.
4. False-positive and false-negative measurements, with precision and recall reported.
5. Battery, background-execution, permission-revocation and interrupted-session behaviour.

See [docs/release-readiness.md](docs/release-readiness.md) for the release checklist.
