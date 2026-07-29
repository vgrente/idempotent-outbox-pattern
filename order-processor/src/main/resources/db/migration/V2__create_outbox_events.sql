CREATE TABLE outbox_events (
    event_id     UUID        NOT NULL,
    order_id     UUID        NOT NULL REFERENCES orders (order_id),
    payload      JSONB       NOT NULL,
    published    BOOLEAN     NOT NULL DEFAULT false,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ,
    CONSTRAINT pk_outbox_events PRIMARY KEY (event_id)
);

CREATE INDEX idx_outbox_unpublished ON outbox_events (created_at)
    WHERE published = false;