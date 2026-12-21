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
- If foreground promotion fails, the service does not mark itself as running.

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
