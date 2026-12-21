# CellShield architecture

## Runtime flow

1. The dashboard checks location and phone-state permissions before requesting a scan.
2. A user action starts `BTSDetectionService` as a location-type foreground service.
3. The service recovers any previous active-session marker and persists the new session-start event before scanning.
4. `BTSDetector` reads Android `allCellInfo` and the currently reported network operator/type.
5. Cell records with invalid timestamps, age greater than 60 seconds, unsupported radio technologies, invalid cell identities or unusable measurements are excluded.
6. `DetectionHeuristics` evaluates the remaining observations. It returns a capped score from 0 to 2, explanatory notes, and no suspicious-cell identity.
7. `DetectionBroadcaster` sends the result to `DashboardViewModel`, which updates the Compose dashboard.
8. A non-zero score is stored as a local anomaly-history event at most once every five minutes per service session. It does not trigger a confirmed-threat notification.
9. On a normal stop, the service waits for the active scan and session-start write, persists the session summary, then clears the active marker.

## Component responsibilities

| Component | Responsibility |
|---|---|
| `BTSDetector` | Android telephony adapter and conversion into platform-independent observations |
| `DetectionHeuristics` | Conservative, deterministic anomaly rules |
| `CellObservationFreshness` | Rejects stale or invalid cell timestamps |
| `BTSDetectionService` | Foreground lifecycle, polling, session persistence and anomaly history |
| `ScanStartPolicy` | Pure policy for deciding whether a service start may proceed |
| `AnomalyHistoryPolicy` | Pure five-minute history-write cooldown |
| `DetectionBroadcaster` | Service-to-UI result stream |
| `DashboardViewModel` | UI state, local history and export operations |
| `HistoryDao` / `AppDatabase` | Local Room persistence |

## Data and privacy boundary

- There is no account, authentication service, cloud database or application Internet permission.
- Android app-data backup is disabled.
- Location permission is requested because Android gates cell-information access behind it; the current scanner does not save device location.
- Local history remains on the device unless the user explicitly exports it or shares an export.
- The history screen can delete all local events after confirmation.
- The database retains a legacy nullable location column for schema compatibility, but current scanner code leaves it null and the UI/export paths omit it.

## Detection contract

The detector deliberately does not set `isThreats`, `isDowngrade`, or a suspicious cell identity from the current weak indicators. In particular:

- Strong signal strength is context, not evidence.
- Roaming and operator mismatch are context, not evidence.
- Mixed radio technologies are normal in many environments.
- A 2G connection with a visible LTE/NR cell only increments the score when the visible higher-generation cell reports the same serving PLMN.
- Rapid visible-cell-count changes can be caused by mobility, handovers and ordinary radio conditions.
- No usable observations means inconclusive, not safe.

A score of 1 or 2 is not a probability, confidence percentage, or proof of an attack. Automatic radio changes are not attempted; response guidance opens Android settings for the user to make optional changes manually.

## Test layers

- `DetectionHeuristicsTest`: individual weak-indicator rules, missing data and invalid identities.
- `DetectionScenarioDatasetTest`: deterministic synthetic scenarios, including same/different/unknown operator cases.
- `CellObservationFreshnessTest`: age boundaries and invalid timestamps.
- `ScanStartPolicyTest`: permission and service-start decisions.
- `AnomalyHistoryPolicyTest`: cooldown, failed writes, clock rollback and session reset.

Synthetic tests verify software behaviour. They do not measure detection performance or replace controlled, independently verified field/lab validation.
