-- Ride chat schema.
--
-- Copied verbatim from Rider_BookingsAPI/src/main/resources/db/migration/V1__baseline_schema.sql
-- (the `ride_chats` / `ride_chat_entries` section) — no column renames, no added FK to
-- ride_requests(id). ride_chats.ride_id is the ride's id by convention (this service's
-- ChatService verifies that convention against ride_requests at read/write time instead
-- of a DB-level FK), exactly mirroring the monolith's JPA adapter, which also declared no
-- FK back to its own ride_requests table.
CREATE TABLE ride_chats (
    ride_id      VARCHAR(255) PRIMARY KEY,
    last_updated TIMESTAMP
);

CREATE TABLE ride_chat_entries (
    id          VARCHAR(255) PRIMARY KEY,
    ride_id     VARCHAR(255) NOT NULL REFERENCES ride_chats(ride_id),
    message_id  VARCHAR(255),
    sender_id   VARCHAR(255),
    sender_role VARCHAR(255),
    message     TEXT,
    timestamp   TIMESTAMP
);
CREATE INDEX idx_ride_chat_entries_ride_id_timestamp ON ride_chat_entries(ride_id, timestamp);
