-- Every finished ride's sale is booked once to the commission ledger in Rider_FranchiseService, company-run or franchise
-- (docs/OPERATING_MODEL_DESIGN.md, section 6). The ride row is the work queue, as for wallet settlement: a ride with an operator
-- and a fixed split but no sale_posted_at has not been booked yet, so a franchise-service outage only delays it.
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS sale_posted_at TIMESTAMP;
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS sale_post_attempts INTEGER;
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS next_sale_post_at TIMESTAMP;
-- The posting job reads only rides waiting to be booked; the condition is repeated literally in the query so it can use this.
CREATE INDEX IF NOT EXISTS idx_ride_requests_sale_unposted ON ride_requests (created_at, id)
    WHERE sale_posted_at IS NULL AND driver_share IS NOT NULL AND operator_type IS NOT NULL;
