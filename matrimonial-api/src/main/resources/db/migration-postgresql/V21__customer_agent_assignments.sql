-- Who manages each customer. One current row per customer (the previous agent and the reason are kept on it). A NULL agent_user_id
-- means the customer waits in the franchise pool. Backfilled from the earliest agent referral of each customer.
CREATE TABLE customer_agent_assignments (
  id varchar(255) NOT NULL,
  tenant_id varchar(64) NOT NULL,
  customer_user_id varchar(255) NOT NULL,
  agent_user_id varchar(255) NULL,
  franchise_id varchar(64) NULL,
  previous_agent_user_id varchar(255) NULL,
  assigned_at timestamptz NOT NULL,
  assigned_by varchar(255) NULL,
  reason varchar(100) NULL,
  PRIMARY KEY (id)
);
CREATE UNIQUE INDEX ux_caa_customer_user_id ON customer_agent_assignments (customer_user_id);
CREATE INDEX ix_caa_tenant_agent ON customer_agent_assignments (tenant_id, agent_user_id);

INSERT INTO customer_agent_assignments
  (id, tenant_id, customer_user_id, agent_user_id, franchise_id, assigned_at, assigned_by, reason)
SELECT gen_random_uuid()::text, COALESCE(NULLIF(u.tenant_id, ''), 'default'), r.referred_user_id, r.agent_user_id, u.franchise_id,
       r.created_at, 'MIGRATION', 'BACKFILL'
FROM (
  SELECT x.*, ROW_NUMBER() OVER (PARTITION BY x.referred_user_id ORDER BY x.created_at, x.id) AS rn
  FROM referrals x WHERE x.agent_user_id IS NOT NULL
) r
JOIN users u ON u.id = r.referred_user_id
WHERE r.rn = 1;
