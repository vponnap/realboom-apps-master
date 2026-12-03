-- Refresh tokens, stored per session so a mobile client can mint a new access token
-- without re-asking for the password. Only the SHA-256 hash is kept (a leaked session
-- store must not yield usable credentials), and `refresh_expires_at` governs how long
-- the session may keep refreshing - deliberately independent of the much shorter
-- security_policy.session_timeout_minutes idle window, which exists for browsers.
-- Nullable: sessions created before this migration simply cannot be refreshed.

ALTER TABLE `user_sessions`
  ADD COLUMN `refresh_token_hash` varchar(255) NULL,
  ADD COLUMN `refresh_expires_at` datetime(6) NULL,
  ADD UNIQUE KEY `UK_user_sessions_refresh_token_hash` (`refresh_token_hash`);
