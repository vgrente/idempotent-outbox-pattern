# Grafana Dashboard Provisioning — Design

| Field         | Value                                                    |
|---------------|-----------------------------------------------------------|
| Author        | Vincent                                                    |
| Status        | Approved                                                   |
| Created       | 2026-07-10                                                 |
| Relates to    | docs/plans/idempotent-outbox-poc.md — Milestone M4, OBS-02 |

## 1. Goal

Provision a Grafana dashboard automatically (no manual import) that tells the three-metric story defined in the spec: outbox lag rising/draining, published throughput, and duplicates absorbed under forced redelivery.

## 2. How Arconia LGTM dev services provisions dashboards

The `arconia-dev-services-lgtm` module runs the `grafana/otel-lgtm` container. That image's Grafana instance reads dashboard providers from `/otel-lgtm/grafana/conf/provisioning/dashboards/`. Arconia's `arconia.dev.services.lgtm.resources` property copies classpath or filesystem resources into the running container at startup (read-only), using `source-path` / `container-path` pairs.

There is no dedicated "drop a JSON in a magic folder" convention in Arconia itself (that pattern belongs to Quarkus's own dev-services integration, not Arconia) — the resources property is the documented mechanism for Spring Boot + Arconia.

## 3. Files

Under `order-processor/src/main/resources/grafana/`:

- `dashboards/outbox-story.json` — one dashboard, three time-series panels:
  1. **Outbox pending** — `poc.outbox.pending` gauge, shows lag rising then draining
  2. **Outbox published (rate)** — `rate(poc_outbox_published_total[1m])`
  3. **Duplicates skipped (rate)** — `rate(poc_consumer_duplicates_skipped_total[1m])`, split by the `consumer` tag (legend `{{consumer}}`) so order-processor and event-consumer plot as separate series
- `provisioning/dashboards.yaml` — standard Grafana dashboard-provider config pointing its `path` at the custom dashboards folder inside the container

Panel datasource references are by **type** (`prometheus`), not a hardcoded UID, since the exact UID the `otel-lgtm` image pre-provisions isn't documented and guessing wrong would silently break the panels.

## 4. Wiring

`order-processor/src/main/resources/application.yml` gets two `arconia.dev.services.lgtm.resources` entries copying the two files/folders above into:
- `/otel-lgtm/grafana/conf/provisioning/dashboards/custom` (the dashboards folder)
- `/otel-lgtm/grafana/conf/provisioning/dashboards/custom.yaml` (the provider config)

Only `order-processor` needs this. `arconia.dev.services.lgtm.shared` defaults to `true`, so when `order-processor` and `event-consumer` both run in dev mode they share one LGTM container — whichever starts first provisions it.

## 5. Verification

Boot `order-processor` (and optionally `event-consumer`) locally with Docker running, open the Grafana UI Arconia logs to it, confirm:
- The dashboard is present without a manual import step
- Setting `producer.duplicate-probability=1.0` and `poller.fail-mark-probability=1.0` moves all three panels visibly

No automated test is planned for the dashboard JSON itself — it's a visual/manual verification artifact, consistent with OBS-02's done-when criteria in the dev plan.

## 6. Out of scope

- Alerting rules
- Dashboard variables/templating (single dashboard, fixed panels — no need for a datasource picker given only one Prometheus source exists)
- Home-dashboard default (`GF_DASHBOARDS_DEFAULT_HOME_DASHBOARD_PATH`) — not required by the spec