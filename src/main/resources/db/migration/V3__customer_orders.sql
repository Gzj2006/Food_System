CREATE TABLE orders (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_no VARCHAR(40) NOT NULL UNIQUE,
    user_id BIGINT NOT NULL,
    store_id BIGINT NOT NULL,
    store_name VARCHAR(60) NOT NULL,
    request_key VARBINARY(256) NOT NULL,
    request_hash BINARY(32) NOT NULL,
    state VARCHAR(20) NOT NULL,
    subtotal_fen BIGINT NOT NULL CHECK (subtotal_fen > 0),
    delivery_fee_fen BIGINT NOT NULL CHECK (delivery_fee_fen >= 0),
    total_fen BIGINT GENERATED ALWAYS AS (subtotal_fen + delivery_fee_fen) STORED,
    recipient VARCHAR(40) NOT NULL,
    phone VARCHAR(24) NOT NULL,
    address VARCHAR(200) NOT NULL,
    note VARCHAR(200) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    expires_at TIMESTAMP(6) NOT NULL DEFAULT (CURRENT_TIMESTAMP(6) + INTERVAL 15 MINUTE),
    paid_at TIMESTAMP(6) NULL,
    UNIQUE KEY uq_checkout (user_id, request_key),
    KEY ix_customer_history (user_id, created_at, id),
    KEY ix_due_orders (state, expires_at),
    FOREIGN KEY (user_id) REFERENCES users(id),
    FOREIGN KEY (store_id) REFERENCES stores(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE order_items (
    order_id BIGINT NOT NULL,
    dish_id BIGINT NOT NULL,
    name VARCHAR(80) NOT NULL,
    price_fen BIGINT NOT NULL CHECK (price_fen > 0),
    quantity INT NOT NULL CHECK (quantity BETWEEN 1 AND 99),
    PRIMARY KEY (order_id, dish_id),
    FOREIGN KEY (order_id) REFERENCES orders(id),
    FOREIGN KEY (dish_id) REFERENCES dishes(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE order_events (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    state VARCHAR(20) NOT NULL,
    actor VARCHAR(12) NOT NULL,
    occurred_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (order_id) REFERENCES orders(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE payments (
    order_id BIGINT NOT NULL,
    payment_no VARCHAR(50) NOT NULL UNIQUE,
    kind VARCHAR(8) NOT NULL CHECK (kind IN ('PAY', 'REFUND')),
    amount_fen BIGINT NOT NULL CHECK (amount_fen > 0),
    succeeded_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (order_id, kind),
    FOREIGN KEY (order_id) REFERENCES orders(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
