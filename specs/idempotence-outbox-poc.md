# Idempotence + Outbox POC — Project Note

| Field          | Value                                           |
|----------------|-------------------------------------------------|
| Author         | Vincent                                         |
| Status         | Built (2026-06-22)                              |
| Created        | 2026-06-22                                      |
| Last Updated   | 2026-06-24 (synced to projects folder)          |
| Pattern theory | [[Idempotent-Event-Processing-Patterns]]        |

> The full pattern write-up (six-step design, the three named patterns, the interview delivery rail) lives in [[Idempotent-Event-Processing-Patterns]]. This note is the project-side record of the runnable POC that implements it. There was no separate spec document — the POC was built directly and delivered as a zip + README.

---

## 1. Goal

Make idempotency and the transactional outbox **visible**, not theoretical: a small runnable system where forced duplicates are injected on purpose and Grafana shows the idempotent consumers staying correct. Doubles as interview material ("how do you monitor an outbox").

Stack: Kotlin / Spring Boot / Kafka / Postgres. Infra via Arconia dev services (Postgres, Kafka, Grafana LGTM) — no docker-compose needed.

## 2. Topology (4 components)

Two at-least-once hops, an idempotent consumer guarding each.

```mermaid
graph LR
    P["order-producer<br/>emits Order keyed by order_id"] -->|"orders topic"| PR["order-processor<br/>idempotent consumer"]
    PR -->|"business row + outbox row<br/>in ONE transaction"| DB[("Postgres")]
    POLL["outbox-poller<br/>drains unpublished rows"] --> DB
    POLL -->|"order-events topic"| EC["event-consumer<br/>idempotent, dedup on event_id"]
    EC --> DB
```

- **order-producer** — emits `Order` keyed by `order_id`.
- **order-processor** — idempotent consumer of `orders`. Writes the business row **and** the outbox row in ONE transaction. `INSERT ... ON CONFLICT (order_id) DO NOTHING`; no insert means duplicate → skip and count.
- **outbox-poller** — drains unpublished outbox rows, publishes to Kafka, then marks them published. At-least-once.
- **event-consumer** — idempotent consumer of `order-events`, dedup on `event_id` with `ON CONFLICT DO NOTHING`.

## 3. Core idempotent write

The database is the consistency anchor; at-least-once delivery + idempotent write = exactly-once in effect.

```sql
INSERT INTO invoices (order_id, amount, ...)
VALUES (:orderId, :amount, ...)
ON CONFLICT (order_id) DO NOTHING
RETURNING invoice_id;
```

A row back → new, proceed with side effects. Nothing back → duplicate, skip everything. The business key (`order_id`) is the idempotency key; the outbox publishes with `event_id` as the downstream idempotency key.

Offset order: write Postgres → commit DB transaction → then commit the Kafka offset (so a crash in the gap replays into a no-op). `enable.auto.commit=false`, manual ack `AckMode.MANUAL_IMMEDIATE`.

## 4. Forced-duplicate knobs

The point of the POC — make redeliveries happen on demand so the metrics tell a story:

- `producer.duplicate-probability` — re-emits an `order_id` for the inbound consumer.
- `poller.fail-mark-probability` — skips mark-published after a successful publish (simulated crash), so the row republishes next tick and the downstream consumer sees a duplicate.

## 5. Observability — three story metrics

| Metric                            | Type                    | Meaning                                       |
|-----------------------------------|-------------------------|-----------------------------------------------|
| `poc.outbox.pending`              | gauge                   | outbox lag (unpublished rows)                 |
| `poc.outbox.published`            | counter                 | rows published by the poller                  |
| `poc.consumer.duplicates.skipped` | counter (tag: consumer) | duplicates absorbed by an idempotent consumer |

Dashboard story: `pending` rises then drains; `duplicates_skipped` climbs as injected redeliveries increase. This is the answer to "how do you monitor an outbox": a pending gauge for lag, plus a duplicate counter proving the downstream consumer stays correct under forced redelivery.

## 6. Run notes

- First-run risk: Spring Boot ↔ Arconia BOM version pairing in `gradle.properties`.
- Run `gradle wrapper` once (no wrapper jar shipped in the zip).

## 7. Relation to the pattern theory

Implements, from [[Idempotent-Event-Processing-Patterns]]: the **Idempotent Consumer** (steps 1–4, business-key dedup) and the **Transactional Outbox** (step 5, polling-publisher form). Saga is the third related pattern but is not part of this POC.
