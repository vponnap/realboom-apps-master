-- Admin-panel-specific overlay on top of a Rider_UAM user account (id = the UAM user's own id).
-- UAM owns identity/credentials/roles; this table only holds the admin-panel fields UAM's
-- UpsertUserRequest has no room for (permissions[], totpEnabled, forcePasswordChange).
-- The pre-existing `admin_users` table above is unrelated legacy schema from AdminAPI's own,
-- now-removed local admin login -- not reused here, see JwtTokenService's class javadoc.

CREATE TABLE admin_user_overlays (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_admin_user_overlays_created_at ON admin_user_overlays (created_at);
