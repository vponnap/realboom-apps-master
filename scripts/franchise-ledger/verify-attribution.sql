-- READ-ONLY. Run against the FRANCHISE database after backfill-attribution.mjs, and compare with the export's row counts.
-- psql "<franchise conn>" -v ON_ERROR_STOP=1 -c "SET default_transaction_read_only = on" -f verify-attribution.sql

-- 1. Customers attributed per organization, application and source (BACKFILL = copied by the script; others written live).
SELECT tenant_id, application_code, source, count(*) AS customers,
       count(agent_user_id) AS with_agent, count(referrer_user_id) AS with_referrer, count(franchise_id) AS with_franchise
FROM customer_attribution
GROUP BY tenant_id, application_code, source
ORDER BY tenant_id, application_code, source;

-- 2. Attributions naming a franchise the organization does not have (must be empty: the endpoint refuses them).
SELECT a.tenant_id, a.customer_user_id, a.franchise_id
FROM customer_attribution a
WHERE a.franchise_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM franchise f WHERE f.id = a.franchise_id AND f.tenant_id = a.tenant_id);

-- 3. Agents attributed to a franchise they are not a member of (to review by hand; the posting path still pays only an agent
--    whose attribution names the sale's own franchise or none).
SELECT a.tenant_id, a.franchise_id, a.agent_user_id, count(*) AS customers
FROM customer_attribution a
WHERE a.agent_user_id IS NOT NULL AND a.franchise_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM franchise_member m
                  WHERE m.franchise_id = a.franchise_id AND m.tenant_id = a.tenant_id AND m.user_id = a.agent_user_id)
GROUP BY a.tenant_id, a.franchise_id, a.agent_user_id;
