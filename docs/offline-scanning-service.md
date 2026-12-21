# Offline scanning service lifecycle

CellShield performs on-device cellular observations through a foreground service.
The service displays an ongoing notification while scanning and uses a 10-second
polling interval to avoid unnecessarily aggressive telephony polling and battery use.

## Start and stop behavior

- An explicit start action promotes the service to foreground before marking it
  as running and starting the scan loop.
- An explicit stop action cancels the scan loop, writes a local session summary,
  removes the foreground notification, and stops the service.
- The service uses `START_STICKY`. If Android recreates it after process death
  with a null start intent, it starts a new session rather than remaining alive
  without a scan loop.
- Unknown service actions are ignored and do not create a session.
- Before starting or resuming, the service verifies that location and phone-state
  permissions are still granted.
- If permissions are missing or foreground promotion fails, the service exits
  without marking itself as running or retaining a sticky restart request.
- If a required permission is revoked during a scan, the service ends the session
  instead of repeatedly polling and logging permission failures.
- A small local SharedPreferences marker records the active session start time.
  On the next successful service start, an outstanding marker is converted into
  an "interrupted" history event before a new session is recorded.
- The scan loop waits for session recovery, marker persistence, and the new
  session-start history write to complete. If initialization cannot be persisted,
  scanning does not begin.
- Shutdown cancels and awaits the in-flight scan before reading final counters.
  The session-start history write is also awaited before the normal or best-effort
  teardown summary write. During `onDestroy`, the service-owned coroutine scope
  remains alive until that pending write has completed; otherwise cancelling the
  scope first could cancel the write being awaited. The active marker is cleared
  only after a summary is successfully stored.

## Persistence limits

Session start and summary records are stored in Room. A teardown summary is
attempted from `onDestroy`, but Android may terminate a process without calling
that callback. Therefore, a session interrupted by force-stop, abrupt process
termination, device shutdown, or storage failure may not have a final summary.
The app must not present an interrupted session as a normally completed scan.

## Platform restrictions

Android may restrict background execution, telephony data freshness, and
foreground-service starts depending on OS version, permission state, battery
settings, and vendor behavior. `START_STICKY` is a restart request, not a
guarantee that scanning will resume immediately or at all. Users can stop or
restrict the app through system settings.

## Detection interpretation

The service records observation counts and weak anomaly indicators only.
A scan count is the number of scan attempts completed by CellShield; it is not
the number of towers, unique cells, or confirmed threats. Public Android
telephony observations do not independently prove a fake base station.

When the heuristic score is non-zero, the service stores a local
"Network anomaly indicators observed" history event no more than once every
five minutes. The event contains the indicator score and short reason list;
it does not identify a suspicious cell, trigger a threat notification, or
claim that a fake base station was detected. The five-minute limit is per
service session, not a guarantee of a complete event log.

The 2G-with-LTE/5G indicator is counted only when Android reports a valid
serving-network operator and at least one visible LTE/NR cell with the same
operator identity. A visible higher-generation cell from another operator, or
one with a missing operator identity, is recorded as context but does not raise
the risk score. This reduces false positives at the cost of missing some
potentially relevant observations when Android omits PLMN data. Even a
same-operator match remains a weak indicator, not proof of a forced downgrade.
