-- The franchise a customer belongs to (the id of a franchise in Rider_UAM), so people of a franchise only see their own
-- customers. Null for every existing row and for customers outside any franchise. (The PostgreSQL set has the same change as V13.)
ALTER TABLE users ADD COLUMN franchise_id VARCHAR(64) NULL;
CREATE INDEX idx_users_franchise ON users (franchise_id);
