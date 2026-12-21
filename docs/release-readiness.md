# Release readiness checklist

CellShield is currently a research prototype. A successful Gradle build and a working UI do not establish detection accuracy or production readiness.

## Engineering verification

- [ ] Run `./gradlew testDebugUnitTest`.
- [ ] Run `./gradlew assembleDebug`.
- [ ] Run `./gradlew assembleRelease` and confirm the unsigned release artifact builds.
- [ ] Confirm GitHub Actions passes the same checks.
- [ ] Install the APK on at least one physical Android 10+ device.
- [ ] Confirm first-run permission explanations and denial/retry paths.
- [ ] Confirm start, ongoing notification, stop and history summary behaviour.
- [ ] Confirm a missing or revoked permission stops scanning without a crash.
- [ ] Confirm Android Settings changes are reflected after returning to the app.
- [ ] Confirm export works for a single day, a multi-day range, and an empty range.
- [ ] Confirm the app remains usable with no network connection.

## Cellular observation validation

- [ ] Collect normal-network baselines from multiple handset models.
- [ ] Include different carriers, SIM/eSIM configurations, roaming and dual-SIM states.
- [ ] Include weak coverage, handovers, idle/connected transitions and normal 2G fallback.
- [ ] Record Android version, device model, carrier context and measurement limitations.
- [ ] Exclude subscriber identifiers, phone numbers, precise location and other personal data.
- [ ] Use authorised controlled lab scenarios for any attack-labelled sample.
- [ ] Keep independently documented ground truth separate from heuristic output.
- [ ] Report false positives, false negatives, precision, recall and sample sizes.

## Privacy and data handling

- [ ] Verify that the manifest does not request Internet access.
- [ ] Verify app-data backup remains disabled unless a documented privacy review changes this decision.
- [ ] Confirm that location is not written into the local event history.
- [ ] Confirm exports contain only the fields the user expects.
- [ ] Review logs to ensure no subscriber identifiers or sensitive device identifiers are written.

## Release packaging

- [ ] Increment versionCode and versionName for a release candidate.
- [ ] Build a fresh release APK/AAB from the exact tagged commit.
- [ ] Review the merged manifest and dependency report.
- [ ] Review open-source dependency licences and any institutional project restrictions.
- [ ] Verify signing and key custody outside the repository.
- [ ] Do not publish a detection-accuracy claim without the validation evidence above.
- [ ] Keep the release notes explicit that anomaly indicators are not proof of a fake base station.

## Current known limitations

- Android public telephony APIs expose a partial and device-dependent view of the radio environment.
- Cell information may be stale, omitted, permission-restricted or vendor-filtered.
- The current heuristic score is capped at 2 and is not a probability or threat confidence.
- A same-PLMN 2G plus LTE/NR observation is still only a weak indicator.
- Android may terminate the process without calling Service.onDestroy; final session summaries are best-effort.
- The app cannot programmatically force Airplane Mode or disable 2G on modern Android without privileged/system-level access.
