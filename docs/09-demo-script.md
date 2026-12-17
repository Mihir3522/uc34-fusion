# 09 · Jury Demo Script (23–24 Dec, ~7 minutes)

**Preparation (≥ 30 min before):**
- The stack has been running for at least 15 minutes, so PMP-07 (a duty pump that runs continuously) is thermally settled.
- Open three browser tabs: Fleet, Alerts, Threshold vs fusion. Open Grafana in a fourth tab.
- Sign in as `engineer`.

| # | Brief step | What to do | What to say |
|---|---|---|---|
| 0 | Problem | Show the Grafana panel "Threshold alarms vs fusion alerts / min" | "Today every sensor has its own fixed limit. Normal transients like motor inrush, pressure surge and road bumps trip them all day." |
| 1 | Stream from 20 assets | Fleet page: 20 tiles updating every 2 s; Grafana "Ingested readings / s" ≈ 1,360 | "Vibration at 50 Hz, current 10 Hz, pressure 5 Hz, temperature, CAN speed and GPS at 1 Hz. Six sensor types at five rates, aligned on one clock. Each tile shows the mode, detected automatically." |
| 2 | Threshold alarms flood vs fusion | Run `./scripts/demo_inject.sh PMP-07 bearing_wear`. Show the Comparison → Live: threshold alarms keep counting; alerts page is quiet. | "We have just started a bearing wear on PMP-07. Watch the two methods." |
| 3 | Single explained alert | After about 1.5–3 min, **one** alert appears on PMP-07. Open it. | "One alert, not dozens. It names vibration, and as the bearing heats up, bearing temperature, as the drivers. Pattern: bearing wear. Every later abnormal second is grouped into this alert; see the counter." |
| 4 | Health index drops | Open asset PMP-07: the trend falls from ~100 into red | "The health index fuses all signals into one number per asset. Every asset in the fleet has one." |
| 5 | Reduced false alarms | Comparison page → hold-out evaluation | "On 24 hours of unseen data: 99.8 % fewer false alarms, F1 0.91 versus 0.35, every bearing and cavitation fault caught, and on average 75 s earlier than thresholds. A tuned threshold system has no false alarms only because it misses 78 % of faults." |
| 6 | Operator action | Acknowledge the alert with a note → show audit (admin) | "Sign-in for everyone and role checks on the server. Every action is audited." |
| 7 | Close | Models page | "Models are versioned and can be retrained and rolled back. The system is standalone and connects to Samarth/Trackous via REST and Kafka after selection." |

**Fallback:** if the live alert is slow, show the precomputed results in `docs/evidence/` and the Comparison page. They come from the same code.
