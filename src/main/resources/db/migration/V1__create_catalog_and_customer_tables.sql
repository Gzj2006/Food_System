CREATE TABLE stores (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(60) NOT NULL,
    is_open BOOLEAN NOT NULL,
    min_order_fen BIGINT NOT NULL CHECK (min_order_fen >= 0),
    delivery_fee_fen BIGINT NOT NULL CHECK (delivery_fee_fen >= 0),
    version BIGINT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE dishes (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    store_id BIGINT NOT NULL,
    name VARCHAR(80) NOT NULL,
    category VARCHAR(40) NOT NULL,
    price_fen BIGINT NOT NULL CHECK (price_fen > 0),
    stock INT NOT NULL CHECK (stock >= 0),
    status VARCHAR(12) NOT NULL CHECK (status IN ('ON_SALE', 'OFF_SALE')),
    description VARCHAR(500) NOT NULL DEFAULT '',
    version BIGINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMP(6) NULL,
    UNIQUE KEY uq_dish_store (store_id, id),
    KEY ix_dish_catalog (store_id, status, deleted_at, id),
    CONSTRAINT fk_dish_store FOREIGN KEY (store_id) REFERENCES stores(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(254) COLLATE utf8mb4_bin NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(12) NOT NULL CHECK (role IN ('CUSTOMER', 'MERCHANT', 'ADMIN')),
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    store_id BIGINT NULL UNIQUE,
    CONSTRAINT fk_user_store FOREIGN KEY (store_id) REFERENCES stores(id),
    CHECK ((role = 'MERCHANT' AND store_id IS NOT NULL) OR (role <> 'MERCHANT' AND store_id IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE sessions (
    token_hash BINARY(32) PRIMARY KEY,
    user_id BIGINT NOT NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    KEY ix_session_user_expiration (user_id, expires_at),
    CONSTRAINT fk_session_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE cart_items (
    user_id BIGINT NOT NULL,
    store_id BIGINT NOT NULL,
    dish_id BIGINT NOT NULL,
    quantity INT NOT NULL CHECK (quantity BETWEEN 1 AND 99),
    PRIMARY KEY (user_id, store_id, dish_id),
    CONSTRAINT fk_cart_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_cart_store_dish FOREIGN KEY (store_id, dish_id) REFERENCES dishes(store_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
