-- READ-ONLY. Run against the MATRIMONY database (PostgreSQL or MySQL profile). SELECT only.
-- Exports who brought each matrimony customer in, for backfill-attribution.mjs (docs/FRANCHISE_PLAN.md, step 6):
--   * agent_user_id    : the agent who added the customer (referrals.agent_user_id)
--   * referrer_user_id : the customer whose referral code they used (referrals.referrer_profile_id -> profiles.user_id)
--   * franchise_id     : the franchise the customer is tagged with (users.franchise_id)
-- One row per referral, plus one row for a franchise-tagged customer without a referral. Oldest referral first: the franchise
-- service keeps the first value of each field, so the earliest referral wins, exactly as it would have live.
-- PostgreSQL: psql "<conn>" -v ON_ERROR_STOP=1 -c "SET default_transaction_read_only = on" --csv -f export-attribution.sql > attribution.csv
-- MySQL:      mysql --batch -e "source export-attribution.sql" | tr '\t' ',' > attribution.csv
SELECT u.tenant_id        AS tenant_id,
       u.id               AS customer_user_id,
       u.franchise_id     AS franchise_id,
       r.agent_user_id    AS agent_user_id,
       p.user_id          AS referrer_user_id,
       r.created_at       AS attributed_at
FROM referrals r
JOIN users u ON u.id = r.referred_user_id
LEFT JOIN profiles p ON p.id = r.referrer_profile_id
WHERE u.tenant_id IS NOT NULL
  AND (r.agent_user_id IS NOT NULL OR p.user_id IS NOT NULL OR u.franchise_id IS NOT NULL)

UNION ALL

SELECT u.tenant_id, u.id, u.franchise_id, NULL, NULL, u.created_at
FROM users u
WHERE u.tenant_id IS NOT NULL
  AND u.franchise_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM referrals r WHERE r.referred_user_id = u.id)

ORDER BY attributed_at;
