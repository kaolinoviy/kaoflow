-- kaoFlow Database Schema
-- Run this script to initialize the database

CREATE DATABASE IF NOT EXISTS kaoflow CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE kaoflow;

-- Subscription plans
CREATE TABLE IF NOT EXISTS subscription_plans (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(100) NOT NULL,
    description TEXT,
    price_usd   DECIMAL(10, 2) NOT NULL,
    duration_days INT NOT NULL DEFAULT 30,
    max_signals_per_day INT NOT NULL DEFAULT 10,
    features    JSON,
    is_active   BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

-- Subscribers (Telegram users)
CREATE TABLE IF NOT EXISTS subscribers (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    telegram_id     BIGINT NOT NULL UNIQUE,
    username        VARCHAR(100),
    first_name      VARCHAR(100),
    last_name       VARCHAR(100),
    language_code   VARCHAR(10) DEFAULT 'en',
    plan_id         BIGINT,
    subscription_start  DATETIME,
    subscription_end    DATETIME,
    is_active       BOOLEAN NOT NULL DEFAULT TRUE,
    is_banned       BOOLEAN NOT NULL DEFAULT FALSE,
    total_paid_usd  DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    signals_received INT NOT NULL DEFAULT 0,
    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (plan_id) REFERENCES subscription_plans(id) ON DELETE SET NULL
);

-- Trading pairs
CREATE TABLE IF NOT EXISTS trading_pairs (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    symbol      VARCHAR(20) NOT NULL UNIQUE,
    base_asset  VARCHAR(10) NOT NULL,
    quote_asset VARCHAR(10) NOT NULL,
    is_active   BOOLEAN NOT NULL DEFAULT TRUE,
    last_price  DECIMAL(20, 8),
    price_change_24h DECIMAL(10, 4),
    volume_24h  DECIMAL(30, 8),
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Signals
CREATE TABLE IF NOT EXISTS signals (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    pair_id         BIGINT NOT NULL,
    signal_type     ENUM('LONG', 'SHORT') NOT NULL,
    status          ENUM('ACTIVE', 'CLOSED_TP', 'CLOSED_SL', 'CLOSED_MANUAL', 'EXPIRED') NOT NULL DEFAULT 'ACTIVE',
    entry_price     DECIMAL(20, 8) NOT NULL,
    take_profit     DECIMAL(20, 8),
    stop_loss       DECIMAL(20, 8),
    close_price     DECIMAL(20, 8),
    leverage        INT NOT NULL DEFAULT 1,
    confidence      INT NOT NULL DEFAULT 50 COMMENT 'Signal confidence 0-100%',
    pnl_percent     DECIMAL(10, 4),
    indicators_data JSON COMMENT 'Snapshot of RSI/MACD/BB values at signal creation',
    notes           TEXT,
    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    closed_at       DATETIME,
    FOREIGN KEY (pair_id) REFERENCES trading_pairs(id)
);

-- Payments
CREATE TABLE IF NOT EXISTS payments (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    subscriber_id   BIGINT NOT NULL,
    plan_id         BIGINT NOT NULL,
    amount_usd      DECIMAL(10, 2) NOT NULL,
    payment_method  VARCHAR(50),
    transaction_id  VARCHAR(255),
    status          ENUM('PENDING', 'CONFIRMED', 'FAILED', 'REFUNDED') NOT NULL DEFAULT 'PENDING',
    notes           TEXT,
    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    confirmed_at    DATETIME,
    FOREIGN KEY (subscriber_id) REFERENCES subscribers(id),
    FOREIGN KEY (plan_id) REFERENCES subscription_plans(id)
);

-- Price history (candles, stored for chart rendering)
CREATE TABLE IF NOT EXISTS candles (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    pair_id     BIGINT NOT NULL,
    interval_type VARCHAR(10) NOT NULL DEFAULT '1m',
    open_time   BIGINT NOT NULL,
    open_price  DECIMAL(20, 8) NOT NULL,
    high_price  DECIMAL(20, 8) NOT NULL,
    low_price   DECIMAL(20, 8) NOT NULL,
    close_price DECIMAL(20, 8) NOT NULL,
    volume      DECIMAL(30, 8) NOT NULL,
    close_time  BIGINT NOT NULL,
    UNIQUE KEY uk_candle (pair_id, interval_type, open_time),
    FOREIGN KEY (pair_id) REFERENCES trading_pairs(id)
) ENGINE=InnoDB ROW_FORMAT=COMPRESSED;

-- Signal notifications log (who received what)
CREATE TABLE IF NOT EXISTS signal_notifications (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    signal_id       BIGINT NOT NULL,
    subscriber_id   BIGINT NOT NULL,
    sent_at         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    message_id      INT,
    FOREIGN KEY (signal_id) REFERENCES signals(id),
    FOREIGN KEY (subscriber_id) REFERENCES subscribers(id)
);

-- Indexes
CREATE INDEX idx_signals_status ON signals(status);
CREATE INDEX idx_signals_created ON signals(created_at);
CREATE INDEX idx_subscribers_telegram ON subscribers(telegram_id);
CREATE INDEX idx_subscribers_active ON subscribers(is_active, subscription_end);
CREATE INDEX idx_candles_pair_interval ON candles(pair_id, interval_type, open_time);

-- Default subscription plans
INSERT IGNORE INTO subscription_plans (name, description, price_usd, duration_days, max_signals_per_day, features) VALUES
('Free', 'Basic access, delayed signals', 0.00, 36500, 2,
 '{"delayed_minutes": 60, "pairs": ["BTCUSDT"], "indicators": false}'),
('Basic', '5 signals/day, main pairs', 9.99, 30, 5,
 '{"delayed_minutes": 0, "pairs": ["BTCUSDT","ETHUSDT","SOLUSDT"], "indicators": true}'),
('Pro', '10 signals/day, all pairs + indicators', 24.99, 30, 10,
 '{"delayed_minutes": 0, "pairs": "all", "indicators": true, "alerts": true}'),
('Lifetime', 'Unlimited access forever', 199.99, 36500, 999,
 '{"delayed_minutes": 0, "pairs": "all", "indicators": true, "alerts": true, "priority": true}');

-- Default trading pairs
INSERT IGNORE INTO trading_pairs (symbol, base_asset, quote_asset) VALUES
('BTCUSDT', 'BTC', 'USDT'),
('ETHUSDT', 'ETH', 'USDT'),
('SOLUSDT', 'SOL', 'USDT'),
('BNBUSDT', 'BNB', 'USDT'),
('XRPUSDT', 'XRP', 'USDT');
