-- The franchise a customer belongs to (the id of a franchise in Rider_UAM), so people of a franchise only see their own
-- customers. Null for every existing row and for customers outside any franchise. (The MySQL set has the same change as V48.)
ALTER TABLE users ADD COLUMN IF NOT EXISTS franchise_id varchar(64) NULL;
CREATE INDEX IF NOT EXISTS idx_users_franchise ON users (franchise_id);
