# Idempotent Outbox Pattern

A small, runnable demo of two patterns that keep event-driven systems correct under
at-least-once delivery: the **Idempotent Consumer** and the **Transactional Outbox**.
Duplicates are injected on purpose via configurable knobs, and Grafana shows the
system staying correct while it absorbs them.

## Topology

Two at-least-once hops, each guarded by an idempotent consumer:

```mermaid
graph LR
    P["order-producer<br/>emits Order keyed by order_id"] -->|"orders topic"| PR["order-processor<br/>idempotent consumer"]
    PR -->|"business row + outbox row<br/>in ONE transaction"| DB[("Postgres")]
    POLL["OutboxPoller<br/>(inside order-processor)"] --> DB
    POLL -->|"order-events topic"| EC["event-consumer<br/>idempotent, dedup on event_id"]
    EC --> DB
```

| Module            | Role                                                                                 |
|-------------------|--------------------------------------------------------------------------------------|
| `shared`          | Wire contract (`Order`, `OrderEvent`) and Kafka topic names shared by the three apps |
| `order-producer`  | Emits `Order` on a schedule, keyed by `order_id`; occasionally re-emits a recent id  |
| `order-processor` | Idempotent consumer of `orders`; also runs the `OutboxPoller` that drains the outbox |
| `event-consumer`  | Idempotent consumer of `order-events`, dedups on `event_id`                          |

### The idempotent write

The database is the consistency anchor: at-least-once delivery + an idempotent write
gives you exactly-once *in effect*.

```sql
INSERT INTO orders (order_id, customer_id, amount, description)
VALUES (:orderId, :customerId, :amount, :description)
ON CONFLICT (order_id) DO NOTHING
RETURNING order_id
```

A row comes back → new order, proceed (and write the outbox row in the *same*
transaction). Nothing comes back → duplicate, skip everything. `order_id` is the
idempotency key on the inbound hop; `event_id` is the idempotency key on the
outbound hop (`event-consumer`'s `processed_events` table).

Kafka offsets are committed manually, after the DB transaction commits
(`enable.auto.commit=false`, `AckMode.MANUAL_IMMEDIATE`), so a crash between the two
just replays into a no-op on redelivery.

## Prerequisites

- JDK 25 (the build pins a `jvmToolchain(25)`; Gradle will provision it if it isn't
  already installed)
- Docker or a Docker-API-compatible engine (Podman machine, Colima, etc.) running
  locally, for `docker-compose.yml` and for the Testcontainers-backed tests

## Running it

Start the infrastructure:

```bash
docker compose up -d
```

This brings up Postgres (`5432`), Kafka (`9092`), and a Grafana/LGTM stack
(`3000` for the UI, `4317`/`4318` for OTLP ingest).

Then run each Spring Boot app in its own terminal:

```bash
./gradlew :order-producer:bootRun    # localhost:8081
./gradlew :order-processor:bootRun   # localhost:8082 — also runs the outbox poller
./gradlew :event-consumer:bootRun    # localhost:8083
```

`order-processor` and `event-consumer` run their Flyway migrations on startup.
Watch the logs, or open Grafana at `http://localhost:3000` and load the
**Idempotent Outbox Story** dashboard (auto-provisioned, no manual import needed).

## Configuration knobs

The forced-duplicate probabilities are the point of the demo — dial them up to make
redeliveries happen on demand:

| Property                         | Where                             | Default  | Effect                                                                                                      |
|----------------------------------|-----------------------------------|----------|-------------------------------------------------------------------------------------------------------------|
| `producer.rate-ms`               | `order-producer/application.yml`  | `2000`   | How often a new order is emitted                                                                            |
| `producer.duplicate-probability` | `order-producer/application.yml`  | `0.2`    | Chance the producer re-emits a recent `order_id` instead of a new one                                       |
| `poller.interval-ms`             | `order-processor/application.yml` | `5000`   | How often the outbox is polled                                                                              |
| `poller.batch-size`              | `order-processor/application.yml` | `100`    | Max unpublished rows drained per poll                                                                       |
| `poller.fail-mark-probability`   | `order-processor/application.yml` | `0.1`    | Chance the poller "crashes" after publishing but before marking published, so the row republishes next tick |

## Observability

Three metrics tell the whole story:

| Metric                            | Type                      | Meaning                                       |
|-----------------------------------|---------------------------|-----------------------------------------------|
| `poc.outbox.pending`              | gauge                     | Outbox lag — unpublished rows right now       |
| `poc.outbox.published`            | counter                   | Rows successfully published by the poller     |
| `poc.consumer.duplicates.skipped` | counter (tag: `consumer`) | Duplicates absorbed by an idempotent consumer |

With the knobs above turned up, the dashboard shows `pending` rising and draining,
and `duplicates_skipped` climbing for both `order-processor` and `event-consumer` —
proof that redelivery doesn't corrupt anything downstream.

## Testing

```bash
./gradlew test
```

Most tests are plain unit tests (Mockito). `order-processor` and `event-consumer`
also have Testcontainers-backed repository tests
(`OrderRepositoryIntegrationTest`, `EventRepositoryIntegrationTest`) that spin up a
real Postgres, run the Flyway migrations, and exercise the actual
`INSERT ... ON CONFLICT DO NOTHING` SQL — these require a running Docker-API-compatible
engine, same as the compose stack above.
