# 10 · Change Log & Iteration Notes

| When (IST) | Iteration | Change | Reason / evidence |
|---|---|---|---|
| 17 Dec 11:00 | I-0 | Brief analysed; scope, plan, SRS, risk log written | `00`, `01` |
| 17 Dec 11:20 | I-0 | Stack decided: Java 25 + Spring Boot 4, React + TS, Docker Compose + Helm; dedup in scope, edge deferred | Decision with product owner |
| 17 Dec 11:30 | I-0 | R2 occurred: build workspace has no Maven Central / Docker. Java logic isolated in framework-free classes, compiled and tested on JDK 21; full build moved to the server/CI | Risk log R2 |
| 17 Dec 12:00 | I-1 | Architecture, topics and APIs frozen | `02`, `03` |
| 17 Dec | I-2 | Simulator: 20 assets, 6 sensor types at 5 rates, 3 fault types, 4 nuisance transients | `simulator/` |
| 17 Dec | I-2 | First evaluation: F1 0.74, mobile false alarms at idle/transit boundaries | Diagnosis: creep-speed physics in the simulator |
| 17 Dec | I-2 | Simulator fix: transit vibration and current proportional to speed. Road vibration capped below the ISO limit so the baseline is not over-penalised (it went to 820 FA/asset/day before the cap) | Fair baseline |
| 17 Dec | I-2 | Added a tuned (debounced) threshold baseline as a second reference | Honest comparison |
| 17 Dec | I-2 | Threshold margin sweep 1.2–2.5, chose 2.0 (F1 0.90) | `03 §4.3` |
| 17 Dec | I-2 | Streaming engine; test proves streaming == batch | `test_streaming.py` |
| 17 Dec | I-3 | Real-time e2e showed bearing alerts explained by vibration only: warm-up temperature variance hid the bearing heat | e2e evidence |
| 17 Dec | I-3 | Warm-up-aware models (temperature scored after 10 min in mode) + sensor noise floor; margin re-tuned to 3.0 → F1 0.91, 1.05 FA/asset/day, 99.8 % reduction | `03 §4.3` tuning table |
| 17 Dec | I-3 | Alert drivers smoothed with an EWMA so the explanation follows the evolving fault; demo asset PMP-07 set as a continuous-duty pump | `ExplanationBuilder.merge` |
| 18–19 Dec | I-3/I-4 | **To do on the server:** first full Maven build, `docker compose up`, smoke test, load test, SonarQube/Trivy scans; record results in `06-test-report.md §5` | Runbook `07` |
