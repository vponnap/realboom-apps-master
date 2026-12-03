-- Ops feed: a customer of an agent-led organization asked for an introduction (new notification type). MySQL stores the type as an
-- ENUM column, so the list is extended; PostgreSQL stores it as varchar and needs no change.
ALTER TABLE `ops_notifications` MODIFY COLUMN `type` enum('PROFILE_PENDING_REVIEW','REPORT_PENDING','SUCCESS_STORY_PENDING','AGENT_REQUEST') NOT NULL;
