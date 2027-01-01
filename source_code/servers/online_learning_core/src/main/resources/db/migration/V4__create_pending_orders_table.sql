-- Pending orders for SePay (VietQR) payment flow, replacing ZaloPay
CREATE TABLE pending_orders
(
    id             VARCHAR(255) NOT NULL,
    order_code     VARCHAR(255) NOT NULL,
    course_id      VARCHAR(255) NOT NULL,
    user_email     VARCHAR(255) NOT NULL,
    amount         numeric(15,2) NULL,
    status         VARCHAR(50)  NOT NULL,
    reference_code VARCHAR(255) NULL,
    created_at     timestamptz  NULL,
    paid_at        timestamptz  NULL,
    CONSTRAINT pk_pending_orders PRIMARY KEY (id),
    CONSTRAINT uq_pending_orders_order_code UNIQUE (order_code)
);

CREATE INDEX idx_pending_orders_reference_code ON pending_orders (reference_code);
