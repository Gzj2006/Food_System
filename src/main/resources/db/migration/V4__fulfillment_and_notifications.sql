ALTER TABLE orders
    ADD courier_name VARCHAR(40) NULL,
    ADD courier_phone VARCHAR(24) NULL,
    ADD delivered_at TIMESTAMP(6) NULL,
    ADD completed_at TIMESTAMP(6) NULL,
    ADD reject_reason VARCHAR(200) NULL,
    ADD INDEX ix_merchant_orders (store_id, state, created_at),
    ADD INDEX ix_sales_completed (state, completed_at, store_id);
ALTER TABLE order_events ADD reason VARCHAR(200) NULL;
CREATE TABLE mail_tasks (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    event VARCHAR(20) NOT NULL,
    recipient VARCHAR(254) NOT NULL,
    state VARCHAR(12) NOT NULL DEFAULT 'PENDING',
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    lease_token VARCHAR(36) NULL,
    sent_at TIMESTAMP(6) NULL,
    UNIQUE KEY uq_mail_event (order_id, event),
    KEY ix_mail_due (state, next_attempt_at),
    FOREIGN KEY (order_id) REFERENCES orders(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
