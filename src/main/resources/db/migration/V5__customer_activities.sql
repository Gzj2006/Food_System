CREATE TABLE activities (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    type VARCHAR(12) NOT NULL CHECK(type IN ('VIEW','PURCHASE')),
    dish_id BIGINT NOT NULL,
    order_id BIGINT NULL,
    quantity INT NULL,
    occurred_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    UNIQUE KEY uq_purchase (order_id,dish_id,type),
    KEY ix_customer_activity (customer_id,occurred_at,id),
    FOREIGN KEY (customer_id) REFERENCES users(id),
    FOREIGN KEY (dish_id) REFERENCES dishes(id),
    FOREIGN KEY (order_id) REFERENCES orders(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO activities (customer_id,type,dish_id,order_id,quantity,occurred_at)
SELECT o.user_id,'PURCHASE',i.dish_id,o.id,i.quantity,o.paid_at
FROM orders o JOIN order_items i ON i.order_id=o.id WHERE o.paid_at IS NOT NULL;
