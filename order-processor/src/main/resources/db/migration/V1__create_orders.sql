CREATE TABLE orders (
    order_id    UUID           NOT NULL,
    customer_id UUID           NOT NULL,
    amount      NUMERIC(19, 2) NOT NULL,
    description TEXT           NOT NULL,
    created_at  TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT pk_orders PRIMARY KEY (order_id)
);