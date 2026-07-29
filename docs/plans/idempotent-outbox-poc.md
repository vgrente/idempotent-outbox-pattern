# Idempotent Outbox POC — Development Plan

| Field            | Value                                                    |
|------------------|----------------------------------------------------------|
| Author           | Vincent                                                  |
| Status           | Draft                                                    |
| Created          | 2026-06-24                                               |
| Source Spec      | specs/idempotence-outbox-poc.md                          |
| Team Size        | 1 developer                                              |
| Estimated Effort | 18 developer-days (15 raw + 20% buffer)                  |
| Target Start     | TBD                                                      |
| Target Complete  | TBD                                                      |

---

## 1. Executive Summary

Build a 4-component Kotlin/Spring Boot system (order-producer, order-processor, outbox-poller, event-consumer) backed by Kafka and Postgres, running on Arconia dev services. The goal is to make idempotency and the transactional outbox *visible*: forced duplicates are injected on demand via configurable knobs, and Grafana dashboards confirm the system stays correct under redelivery. Estimated 15 raw developer-days (18 with buffer) across 5 milestones. Key risk is the Arconia BOM / Spring Boot version pairing, which should be validated in M1 before any business logic is written.

---

## 2. Assumptions and Constraints

- Single developer (solo)
- Kotlin and Spring Boot are familiar; Arconia dev services may be new (+time buffer in SETUP-02)
- Docker must be running locally — Arconia provisions Postgres, Kafka, and LGTM via Testcontainers, but Docker itself is a prerequisite
- Greenfield project — no existing code to integrate with
- No hard deadline; this is interview / portfolio material
- Gradle Kotlin DSL is the build system
- Flyway for schema migrations
- Spring Kafka with `enable.auto.commit=false` and `AckMode.MANUAL_IMMEDIATE`
- Micrometer + LGTM stack (Grafana + Loki + Tempo + Mimir) via Arconia

---

## 3. Milestone Overview

| #  | Milestone                        | Effort   | Depends On | Deliverable                                               |
|----|----------------------------------|----------|------------|-----------------------------------------------------------|
| M1 | Project Setup                    | 3 days   | —          | All apps boot, connect to Postgres + Kafka via Arconia    |
| M2 | Idempotent Processor + Outbox    | 4 days   | M1         | Order flows producer→processor→DB; duplicates absorbed    |
| M3 | Outbox Poller + Event Consumer   | 3 days   | M2         | Full end-to-end flow with forced duplicates at both hops  |
| M4 | Observability                    | 3 days   | M3         | Grafana showing 3 story metrics under duplicate injection |
| M5 | Testing + Documentation          | 2.5 days | M4         | Integration tests pass; README ready for interview use    |

**Total raw:** 15 days · **With 20% buffer:** 18 developer-days

---

## 4. Detailed Task Breakdown

### Work Stream: SETUP — Project Setup and Infrastructure

#### [SETUP-01] Initialize multi-module Gradle project
- **Milestone:** M1
- **Effort:** S
- **Depends on:** none
- **Done when:** Root `settings.gradle.kts` declares 4 submodules (`shared`, `order-producer`, `order-processor`, `event-consumer`); `./gradlew build` compiles cleanly; Kotlin + Spring Boot plugin versions pinned in `gradle.properties`
- **Notes:** The outbox-poller lives as a `@Scheduled` bean inside `order-processor` — it shares the same process and DB transaction context, which keeps the polling publisher simple. No fifth module needed.

#### [SETUP-02] Configure Arconia dev services
- **Milestone:** M1
- **Effort:** M
- **Depends on:** SETUP-01
- **Done when:** Each Spring Boot app starts and logs successful connection to Arconia-managed Postgres and Kafka; Grafana UI reachable at localhost; no `docker-compose.yml` file exists in the repo
- **Notes:** First-run risk from the spec — verify the `arconia-bom` version compatible with the Spring Boot version in use. Spike if needed (timebox 2h). Add `gradle.properties` entries for both BOM versions with a comment explaining the pairing constraint.

#### [SETUP-03] Create shared module with domain models
- **Milestone:** M1
- **Effort:** S
- **Depends on:** SETUP-01
- **Done when:** `shared` module exports `Order` and `OrderEvent` data classes; Kafka topic name constants defined; both producer and consumer modules compile against shared types

---

### Work Stream: DATA — Schema and Persistence

#### [DATA-01] Write Flyway migrations
- **Milestone:** M1
- **Effort:** S
- **Depends on:** SETUP-02
- **Done when:** `./gradlew bootRun` on `order-processor` runs all migrations successfully; schema contains:
  - `orders` table with `UNIQUE (order_id)` constraint
  - `outbox_events` table with `published` boolean and `published_at` timestamp
  - `processed_events` table with `UNIQUE (event_id)` constraint
  - All tables have `created_at` timestamps
- **Notes:** The `UNIQUE` constraints are load-bearing — the entire idempotency guarantee lives in them. Verify they exist before writing any business logic.

---

### Work Stream: CORE — order-producer

#### [CORE-01] Implement order-producer with duplicate-probability knob
- **Milestone:** M2
- **Effort:** M
- **Depends on:** SETUP-03
- **Done when:** Producer emits `Order` to `orders` topic on a configurable schedule; `producer.duplicate-probability` (0.0–1.0) causes re-emission of a recent `order_id` with the configured probability; each Order has a UUID `order_id`; Kafka records are keyed by `order_id`

---

### Work Stream: CORE — order-processor

#### [CORE-02] Kafka consumer with manual offset commit
- **Milestone:** M2
- **Effort:** M
- **Depends on:** SETUP-02, DATA-01
- **Done when:** `order-processor` consumes from `orders` topic; `enable.auto.commit=false`; `AckMode.MANUAL_IMMEDIATE`; offset is committed only *after* the DB transaction commits; no auto-ack wiring anywhere in the consumer config

#### [CORE-03] Idempotent business write + outbox row in one transaction
- **Milestone:** M2
- **Effort:** L
- **Depends on:** CORE-02
- **Done when:**
  - Single `@Transactional` method executes both: `INSERT INTO orders ... ON CONFLICT (order_id) DO NOTHING RETURNING order_id` and `INSERT INTO outbox_events ...`
  - If the first INSERT returns no row (duplicate), the transaction rolls back and the Kafka offset is still committed (duplicate absorbed, no outbox row written)
  - If the first INSERT returns a row (new), both rows commit atomically
  - Manual `acknowledgment.acknowledge()` called after transaction commit in both branches
- **Notes:** This is the core correctness invariant of the entire POC. Test it with a unit test before moving on.

---

### Work Stream: CORE — outbox-poller

#### [CORE-04] Outbox poller — select, publish, mark
- **Milestone:** M3
- **Effort:** M
- **Depends on:** CORE-03
- **Done when:** `@Scheduled` method in `order-processor` polls `outbox_events WHERE published = false LIMIT 100`; publishes each as `OrderEvent` to `order-events` topic keyed by `event_id`; marks rows `published = true, published_at = now()` after successful publish; each polling cycle is idempotent (safe to run concurrently if needed later)

#### [CORE-05] fail-mark-probability chaos knob
- **Milestone:** M3
- **Effort:** S
- **Depends on:** CORE-04
- **Done when:** `poller.fail-mark-probability` (0.0–1.0) causes the poller to skip the mark-published step after a successful Kafka publish with the configured probability; next poll tick re-publishes the same row; downstream consumer must absorb the duplicate

---

### Work Stream: CORE — event-consumer

#### [CORE-06] Idempotent event-consumer
- **Milestone:** M3
- **Effort:** M
- **Depends on:** SETUP-02, DATA-01
- **Done when:** Consumes from `order-events` topic; deduplicates via `INSERT INTO processed_events (event_id) ... ON CONFLICT (event_id) DO NOTHING`; manual offset commit after DB write (same offset-order discipline as CORE-02/03); duplicate events produce no business side-effect

---

### Work Stream: OBS — Observability

#### [OBS-01] Wire Micrometer story metrics
- **Milestone:** M4
- **Effort:** M
- **Depends on:** CORE-03, CORE-04, CORE-06
- **Done when:** Three metrics registered and emitting:
  - `poc.outbox.pending` — gauge reading `COUNT(*) WHERE published = false` from `outbox_events`
  - `poc.outbox.published` — counter incremented each time the poller marks a row published
  - `poc.consumer.duplicates.skipped` — counter with tag `consumer` (`order-processor` or `event-consumer`), incremented whenever an `ON CONFLICT` produces no insert

#### [OBS-02] Grafana dashboard
- **Milestone:** M4
- **Effort:** M
- **Depends on:** OBS-01
- 
- **Done when:** Dashboard JSON provisioned under `src/main/resources/grafana/` (auto-loaded by Arconia LGTM); dashboard contains three panels telling the story: `pending` rising and draining, `published` climbing, `duplicates_skipped` climbing as knobs increase; dashboard loads without manual import steps

---

### Work Stream: TEST — Testing

#### [TEST-01] Idempotent insert unit test
- **Milestone:** M5
- **Effort:** S
- **Depends on:** CORE-03
- **Done when:** `@SpringBootTest` (or `@DataJpaTest` with Testcontainers Postgres) verifies: inserting the same `order_id` twice results in exactly one row in `orders` and exactly one row in `outbox_events`; second call returns no ID; test is deterministic and fast (<5s)

#### [TEST-02] End-to-end duplicate absorption test
- **Milestone:** M5
- **Effort:** M
- **Depends on:** CORE-05, CORE-06, OBS-01
- **Done when:** Integration test sets `producer.duplicate-probability=1.0` and `poller.fail-mark-probability=1.0`; after N messages, asserts: `orders` row count = unique order count (not total sent); `poc.consumer.duplicates.skipped` counter > 0 for both consumers; no data corruption or exceptions in logs

---

### Work Stream: DOC — Documentation

#### [DOC-01] README with run instructions and interview narrative
- **Milestone:** M5
- **Effort:** S
- **Depends on:** OBS-02
- **Done when:** README covers: prerequisites (Docker, Java 21), `gradle wrapper` first-run step, how to start each app, what the Grafana dashboard shows, what the two knobs do, and a 3-sentence explanation of why this pattern achieves exactly-once in effect

---

## 5. Dependency Graph

```mermaid
graph LR
    SETUP-01 --> SETUP-02
    SETUP-01 --> SETUP-03
    SETUP-02 --> DATA-01
    SETUP-03 --> CORE-01
    SETUP-02 --> CORE-02
    DATA-01 --> CORE-02
    CORE-02 --> CORE-03
    CORE-03 --> CORE-04
    CORE-04 --> CORE-05
    SETUP-02 --> CORE-06
    DATA-01 --> CORE-06
    CORE-03 --> OBS-01
    CORE-04 --> OBS-01
    CORE-06 --> OBS-01
    OBS-01 --> OBS-02
    CORE-03 --> TEST-01
    CORE-05 --> TEST-02
    CORE-06 --> TEST-02
    OBS-01 --> TEST-02
    OBS-02 --> DOC-01
    TEST-01 --> DOC-01
    TEST-02 --> DOC-01
```

---

## 6. Parallel Work Tracks

Solo developer — all tasks are sequential. Suggested daily focus order:

| Day(s) | Task(s)                          | End State                                         |
|--------|----------------------------------|---------------------------------------------------|
| 1      | SETUP-01, SETUP-03               | Gradle project compiles, shared models exist      |
| 2–3    | SETUP-02, DATA-01                | Apps boot, Arconia connected, schema migrated     |
| 4–5    | CORE-01, CORE-02                 | Producer emits; consumer receives with manual ack |
| 6–8    | CORE-03                          | Idempotent write + outbox in one tx; unit tested  |
| 9–10   | CORE-04, CORE-05                 | Poller drains outbox; chaos knob works            |
| 11–12  | CORE-06                          | Event consumer deduplicates correctly             |
| 13–14  | OBS-01, OBS-02                   | Grafana dashboard tells the 3-metric story        |
| 15     | TEST-01, TEST-02, DOC-01         | Tests pass; README written; POC shippable         |

---

## 7. Risk Register

| Risk                                                              | Impact  | Likelihood   | Mitigation                                                                                             |
|-------------------------------------------------------------------|---------|--------------|--------------------------------------------------------------------------------------------------------|
| Arconia BOM + Spring Boot version mismatch                        | High    | Medium       | Verify pairing in SETUP-02 before any business logic; timebox 2h spike                                 |
| ON CONFLICT offset-commit ordering bug                            | High    | Low          | TEST-01 covers this explicitly; review transaction boundary carefully in CORE-03                       |
| Grafana provisioning via Arconia underdocumented                  | Medium  | Medium       | Check Arconia docs during OBS-02; fallback: manual dashboard import with export JSON committed to repo |
| Testcontainers timing flakiness in TEST-02                        | Medium  | Medium       | Use `Awaitility` for async assertions; avoid fixed sleeps                                              |
| poller and consumer running in same JVM causing test interference | Low     | Low          | Isolate with `@SpringBootTest` slice or separate app context per component                             |

---

## 8. Definition of Done (Project Level)

- [ ] All 4 components start cleanly with `./gradlew bootRun` (after `gradle wrapper`)
- [ ] Grafana dashboard loads automatically — no manual import required
- [ ] Setting `producer.duplicate-probability=1.0` causes `poc.consumer.duplicates.skipped` to climb for `order-processor`
- [ ] Setting `poller.fail-mark-probability=1.0` causes `poc.consumer.duplicates.skipped` to climb for `event-consumer`
- [ ] `orders` table never has duplicate `order_id` rows regardless of knob settings
- [ ] TEST-01 and TEST-02 pass in CI (or locally with Docker running)
- [ ] README explains the "why" clearly enough to use as interview talking points

---

## 9. Open Items

- [ ] Confirm Java version target (21 assumed) — update `gradle.properties` accordingly
- [ ] Decide whether `order-processor` and outbox-poller share one Spring Boot app (recommended) or split into two — plan assumes shared app; splitting would add ~1 day for a fifth module
- [ ] Confirm Arconia LGTM version that includes Grafana dashboard provisioning support
