# CellShield

**Proactive Detection and Mitigation of Fake Base Stations in Cellular Networks**

CellShield is an Android research prototype for observing cellular-network information exposed by Android and presenting conservative anomaly indicators. It is designed to work offline without an account or a remote backend. Cellular observations and scan history are processed and stored on the device.

> [!IMPORTANT]
> **Research prototype — not a validated fake-base-station detector.** Android's public telephony APIs expose incomplete information and cannot, by themselves, establish that a base station is fake. CellShield's current heuristic indicators are intended for research, development and interface validation only. Do not rely on this app as a personal safety or network-security guarantee.

## Current capabilities

- Reads available GSM, WCDMA, LTE and NR cell information through Android telephony APIs.
- Filters stale observations (older than 60 seconds), unsupported technologies, malformed identities and unavailable signal values before assessment.
- Applies conservative heuristic rules and displays a capped indicator score from 0 to 2.
- Runs user-started periodic observations through a foreground service with an ongoing notification.
- Stores scan-session events and rate-limited anomaly observations in a local Room database.
- Displays available serving-network and cell information.
- Exports selected history ranges as PDF or plain text.
- Provides user-controlled response guidance that opens relevant Android settings.
- Requires no account and does not request the Android Internet permission.

## Important limitations

CellShield currently does **not**:

- Confirm that a cell or base station is fake.
- Reliably identify IMSI catchers using public Android APIs alone.
- Decode cellular control channels or inspect call and SMS contents.
- Automatically block, disconnect from, or switch away from a base station.
- Toggle Airplane Mode, mobile data or preferred radio technology on the user's behalf.
- Guarantee that a network is safe when no indicator is reported.

A VPN does not protect cellular voice, SMS or radio signalling. A lack of indicators means only that the current heuristic rules did not flag the available observations; it is not proof of network safety.

## Detection score

The score is an indicator count, **not** a probability, confidence percentage or number of fake towers.

| Score | Meaning |
| --- | --- |
| 0 | No current weak-indicator rule fired on usable observations. |
| 1 | One weak indicator fired. |
| 2 | Multiple weak indicators fired; the score is capped at 2. |

If there are no usable observations, the assessment is inconclusive. Strong signal strength, roaming, operator differences, mixed radio technologies and missing Android fields are not independently treated as proof of a fake base station.

Synthetic regression scenarios test software behaviour only. They are not measurements from Malaysian mobile networks and do not establish detection performance. See [the detection test dataset notes](docs/detection-test-dataset.md).

## Requirements

- Android Studio with Android SDK Platform 36 and Build Tools 36.0.0.
- JDK 17 for the Gradle build environment.
- Android 10 (API 29) or later.
- A physical Android device with an active SIM/network connection for meaningful telephony observations.

An emulator can be used to validate UI and local database flows, but it is not a substitute for measurements from a real cellular modem and network.

## Build from source

Clone the default branch:

```bash
git clone https://github.com/public0x/cellshield-app.git
cd cellshield-app
```

On Windows (Git Bash):

```bash
./gradlew.bat testDebugUnitTest
./gradlew.bat assembleDebug
```

On macOS/Linux:

```bash
chmod +x ./gradlew
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

The debug APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Install it on a connected Android device with:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The release build is not configured with a distributable signing key. Do not commit signing keystores, passwords or other release credentials to this repository.

## Project documentation

- [Architecture](docs/architecture.md) — application components and data flow.
- [Detection test dataset](docs/detection-test-dataset.md) — synthetic scenarios and interpretation.
- [Offline scanning service](docs/offline-scanning-service.md) — service behaviour and lifecycle.
- [Release readiness](docs/release-readiness.md) — validation and release checklist.

## Privacy and permissions

Android gates access to cellular cell information behind location and phone-state permissions. CellShield requests the permissions needed for its telephony observations. The app does not save device GPS location. Scan history is stored in the local Room database. The application manifest does not request Internet access, and Android app-data backup is disabled.

Review the in-app permission explanations and Android system permission prompts before enabling scanning.

## Validation required before broader release

Before describing CellShield as validated or production-ready, the project needs controlled evaluation against:

1. Normal-network baselines across multiple devices, Android versions, carriers and locations.
2. Roaming, handover, weak-coverage and temporary 2G/3G/4G/5G transitions.
3. Authorised, controlled laboratory scenarios with independently documented ground truth.
4. False-positive and false-negative measurements, with precision and recall reported.
5. Battery use, background execution, permission revocation and interrupted-session behaviour.

See [the release-readiness checklist](docs/release-readiness.md).

## Project status

CellShield is an ongoing research and development project. The current repository state is an offline-first prototype, not a production security product. Features, supported Android behaviour and research findings may change as validation progresses.

## Contributing and licensing

Please read [CONTRIBUTING.md](CONTRIBUTING.md) before proposing changes and [SECURITY.md](SECURITY.md) before reporting a security concern.

No open-source licence is currently specified in this repository. Unless and until an authorised project rights holder adds a licence, no additional permission to use, modify or redistribute this code is granted beyond rights provided by applicable law. See the repository owner or authorised project maintainer for licensing clarification.
