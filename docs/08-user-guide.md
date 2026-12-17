# 08 · User Guide

Open `http://<server>:9080` and sign in with your Keycloak account.

| You are | Sign in as (demo) | You can |
|---|---|---|
| Equipment Operator | `operator` | See fleet and alerts; **acknowledge** alerts |
| Reliability Engineer | `engineer` | All of the above, plus **resolve** alerts, retrain/activate models |
| Fleet / Plant Manager | `manager` | Fleet, alerts and the comparison page (read-only) |
| Administrator | `admin` | Everything, plus devices and the audit log (API) |

## Fleet health (home)

Each tile is one asset. It shows:
- **Health index (0–100):** one number that fuses all of the asset's sensors, compared with what is normal for **this asset in its current mode**.
  - ● Good ≥ 80
  - ▲ Watch 50–80
  - ◆ Critical < 50
  - ○ Stale: no data for 30 s
- **Mode:** idle / load / transit, detected automatically.
- **Open alerts:** the number of open fault episodes.

Click a tile to open the asset.

## Asset page

- **Health index trend:** the last 30 min, 2 h or 12 h. Dashed lines mark 80 and 50.
- **Anomaly score:** how far the current combination of signals is from normal. Above 1.0 means outside the learned normal envelope.
- **What is driving the score now:** each sensor's share of the anomaly score, from the model itself.
- **Latest aligned values:** 10-second median of each sensor after alignment.

## Alerts

One alert = **one fault episode**. The alert:
- opens after the abnormal pattern persists (3 of 5 seconds), so a single spike never alerts;
- **groups** every following abnormal second into the same alert, counted as *grouped windows*;
- **clears by itself** when the asset has been normal for 2 minutes;
- **re-opens** if the same asset relapses within 10 minutes, instead of raising a duplicate;
- carries an **explanation**: the driving sensors with their shares, and a likely cause (for example, *vibration + bearing temperature → bearing wear*).

Actions:
- **Acknowledge** (operator): "I have seen it and someone is on it". Optionally add a note.
- **Resolve** (engineer): "The cause is fixed". Add a resolution note.

Both are recorded in the audit log.

## Threshold vs fusion

- **Hold-out evaluation:** the active model's measured results on 24 h of unseen data across 20 assets. It shows false alarms per asset per day, F1, mode accuracy, detection delay and faults detected by type. The three columns are:
  - today's threshold alarms,
  - tuned thresholds (debounced),
  - fusion.
- **Live system:** the same comparison on what the running system produced in the last 1 / 6 / 24 h. It also shows the alert latency and which sensors cause the threshold alarm flood.

## Models (engineer)

- **Retrain from history:** fits new per-asset, per-mode models, evaluates them on hold-out data, stores them in the model registry and activates them.
- **Activate:** switch back to an earlier version at any time (instant rollback).
