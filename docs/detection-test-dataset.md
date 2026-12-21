# CellShield detection regression scenarios

## Purpose

This small synthetic regression set keeps the first-stage heuristic conservative
while the project gathers controlled, reviewable measurements.

**These are hand-authored test inputs, not measurements captured from Malaysian
mobile networks, and not evidence that CellShield can detect or rule out a fake
base station.** They test software behaviour only.

## Scenario coverage

| Scenario | Input pattern | Expected interpretation |
|---|---|---|
| Normal LTE | One operator, registered LTE cells, ordinary signal values | No risk score |
| Roaming/operator difference | SIM and serving-network identifiers differ | Informational; roaming may explain it |
| Very strong signal | One cell reports a very strong signal | Informational; signal strength alone is insufficient |
| Mixed radio technologies | LTE, NR and WCDMA are visible | Informational; coexistence is normal |
| 2G with same-operator LTE/NR visible | Active network is 2G and a visible LTE/NR cell reports the same serving PLMN | Weak indicator only |
| 2G with different/unknown LTE operator | Higher-generation cell belongs to another operator or its PLMN is unavailable | Informational only; no downgrade score |
| Rapid visible-cell count change | Visible count changes sharply over recent samples | Weak indicator only |
| Missing cell data | No cell observations are available | Inconclusive, not a clean bill of health |
| Invalid cell identity | Android sentinel, malformed, or out-of-range cell ID | Record excluded from scoring and valid-cell counts |

## Rules for adding real observations

1. Do not collect or commit subscriber identifiers, phone numbers, IMSI, IMEI,
   precise location, or other personal data.
2. Record device model, Android version, carrier/roaming context, rounded
   timestamp, radio technology, and the exact measurement method.
3. Keep raw observations separate from derived scores. Document unavailable
   or permission-restricted fields rather than filling them with guessed values.
4. Label each record as **normal**, **known network transition**, **controlled
   lab scenario**, or **unknown**. Only a controlled lab scenario with
   independently documented ground truth may be labelled as an attack scenario.
5. Do not tune thresholds against a single handset or carrier. Hold out devices,
   locations and sessions for evaluation.
6. Report false positives, false negatives, precision, recall and the number of
   observations in each class before describing detection performance.

## Current limitation

Android public telephony APIs expose only a partial view of cellular network
behaviour. These heuristic inputs cannot independently confirm a fake base
station. A future research dataset needs controlled, authorised lab captures
with documented ground truth and normal-network baselines.


## Measurement validation regression coverage

The current input adapter rejects stale Android cell records older than
60 seconds, unsupported radio technologies, blank/unknown cell identifiers
and cell IDs outside the documented identifier width for GSM, WCDMA, LTE, or
NR. These records are excluded from both anomaly scoring and the cell counts
shown to the user. Cell freshness is measured using elapsed realtime rather
than wall-clock time. Signal values outside the broad plausible received-power
range (-160 to -1 dBm) are treated as unavailable. Android sentinel values such
as `Int.MAX_VALUE` are therefore treated as unavailable, not as extreme signal
measurements.

The 2G coexistence indicator is counted only when the serving PLMN and visible
LTE/NR cell PLMN match. Different or unavailable PLMN data does not increase
the score. Repeated weak indicators remain capped at a score of 2. They do not
identify a cell as fake, establish a confirmed downgrade, or trigger a
confirmed-threat notification. The score
is an internal anomaly indicator, not a probability or confidence percentage.

## Alerting limitation

The Android public-API observation path does not currently have an independently
validated indicator that can establish a fake base station. Consequently, it
must not emit a confirmed-threat alert merely because weak heuristics persist.
The existing notification and threat-history pathway is reserved for a future
validated evidence source and must remain dormant until such evidence and its
false-positive performance are demonstrated in authorised controlled testing.

Do not describe the current implementation as a validated fake-base-station
detector. It is an offline cellular anomaly-monitoring prototype.
