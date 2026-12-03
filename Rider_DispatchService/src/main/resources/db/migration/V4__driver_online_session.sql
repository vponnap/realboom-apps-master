-- One row per stretch of time a driver was online (opened when they go online, closed when they go offline), so the
-- driver app can show "online time today". At most one open row per driver.
CREATE TABLE IF NOT EXISTS driver_online_session (
    id         BIGSERIAL    PRIMARY KEY,
    driver_id  VARCHAR(255) NOT NULL,
    started_at TIMESTAMP    NOT NULL,
    ended_at   TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_driver_online_session_driver_started ON driver_online_session(driver_id, started_at);
CREATE UNIQUE INDEX IF NOT EXISTS uq_driver_online_session_open ON driver_online_session(driver_id) WHERE ended_at IS NULL;
