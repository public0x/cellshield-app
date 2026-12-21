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
| 2G with LTE visible | Active network is 2G while LTE is also visible | Weak indicator only |
| Rapid visible-cell count change | Visible count changes sharply over recent samples | Weak indicator only |
| Missing cell data | No cell observations are available | Inconclusive, not a clean bill of health |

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
