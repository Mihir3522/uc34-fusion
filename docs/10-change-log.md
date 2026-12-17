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
| 17 Dec 13:30 | I-3 | Added five common modules: Notification Service (in-app + webhook), Reporting & Export (CSV), Administration Console, Workflow & Approval (maker-checker for model activation), Localization (en/hi/gu). Trained models are no longer auto-activated | Coverage of the common package; 25 Python and 21 Java logic tests pass; Spring parts still uncompiled |
| 17 Dec 14:15 | I-3 | Added the six remaining common modules: Configuration & Feature Flags (runtime settings, alert policy now configurable live), Scheduler & Background Jobs, File & Document Management (MinIO), Help & User Guidance, Product & External Connectors (alert-event topic, generic inbound endpoint), Backup, Recovery & Retention (scripts + purge job) | 29 Java logic tests pass; 93 Java files parse; Spring, MinIO, jobs and backup scripts not yet run |
| 17 Dec 14:15 | I-3 | Ran the PyOD benchmark (ECOD F1 0.62, Isolation Forest 0.30 vs 0.91) and corrected the architecture document, which had claimed a benchmark before one existed | `06 §2.2` |
| 17 Dec 14:15 | I-3 | Disclosed that the margin was tuned on the hold-out set; added a confirmation set never used for tuning (F1 0.93, 0.9 FA/asset/day) | `06 §2.1` |
| 17 Dec 14:45 | I-3 | Added the access journey: profile page, user and role management through the Keycloak Admin API, role and responsibility catalogue, sign-in and sign-out audit entries, session limits, stronger password policy | 34 Java logic tests pass; 99 Java files parse; Keycloak calls not yet run |
| 17 Dec 14:25 | I-3 | Database hardening (V5): foreign keys, value checks, maker-checker enforced in the database, indexes, four reporting views, read-only role, data dictionary; standalone installer and self-check | Built and verified on PostgreSQL 18.7 and 16.15 |
| 18–19 Dec | I-3/I-4 | **To do on the server:** first full Maven build, `docker compose up`, smoke test, load test, SonarQube/Trivy scans; record results in `06-test-report.md §5` | Runbook `07` |
