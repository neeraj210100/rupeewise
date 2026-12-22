create schema if not exists rupeewise;
CREATE TABLE users (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    name          VARCHAR(100) NOT NULL,
    email         VARCHAR(160) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    created_at    TIMESTAMP NOT NULL
);

CREATE TABLE transactions (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id      BIGINT        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type         VARCHAR(10)   NOT NULL,
    amount       NUMERIC(14,2) NOT NULL,
    category     VARCHAR(30)   NOT NULL,
    description  VARCHAR(255),
    txn_date     DATE          NOT NULL,
    payment_mode VARCHAR(20),
    created_at   TIMESTAMP NOT NULL
);
CREATE INDEX idx_txn_user_date ON transactions (user_id, txn_date);

CREATE TABLE budgets (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    category      VARCHAR(30)   NOT NULL,
    monthly_limit NUMERIC(14,2) NOT NULL,
    CONSTRAINT uq_budget_user_category UNIQUE (user_id, category)
);

CREATE TABLE goals (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name          VARCHAR(100)  NOT NULL,
    target_amount NUMERIC(14,2) NOT NULL,
    saved_amount  NUMERIC(14,2) NOT NULL,
    target_date   DATE,
    created_at    TIMESTAMP NOT NULL
);
CREATE INDEX idx_goal_user ON goals (user_id);

CREATE TABLE subscriptions (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id           BIGINT        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name              VARCHAR(100)  NOT NULL,
    amount            NUMERIC(14,2) NOT NULL,
    billing_cycle     VARCHAR(15)   NOT NULL,
    next_billing_date DATE          NOT NULL,
    active            BOOLEAN       NOT NULL
);
CREATE INDEX idx_sub_user ON subscriptions (user_id);
