-- READ-ONLY. Run against the WALLET database (Rider_WalletService, PostgreSQL). SELECT statements only.
--   psql "<conn>" -v ON_ERROR_STOP=1 -c "SET default_transaction_read_only = on" -f 02_wallet_check.sql
--
-- The wallet keeps ONE journal per (tenant_id, idempotency_scope, idempotency_key); internal callers use scope 'SERVICE'.
-- A candidate from 01_matrimony_candidates.sql is MISSING only when none of the checks below finds a journal for it.
-- Paste the keys from the candidates into the arrays (one array per kind). Keys are the idempotency_key column of 01.

-- ---- A. Which of my candidate keys already exist? (missing = not in the result) --------------------------------------
WITH candidate(idempotency_key) AS (
    SELECT unnest(ARRAY[
        'MATRIMONY:OFFLINE_COLLECTION:<profile-id-1>',
        'MATRIMONY:OFFLINE_COLLECTION:<profile-id-2>',
        'MATRIMONY:REFERRAL:<referral-id-1>',
        'MATRIMONY:ACTIVATION:<referred-user-id-1>'
    ])
)
SELECT c.idempotency_key,
       j.id AS journal_id, j.tenant_id, j.idempotency_scope, j.journal_type, j.app_code, j.status,
       j.total_amount, j.subject_user_id, j.reference_type, j.reference_id, j.posted_at,
       CASE WHEN j.id IS NULL THEN 'MISSING - safe to replay' ELSE 'ALREADY POSTED - do not replay' END AS verdict
FROM candidate c
LEFT JOIN journal j ON j.idempotency_key = c.idempotency_key      -- any tenant, any scope, any app code on purpose
ORDER BY c.idempotency_key;

-- ---- B. Same business object posted under a DIFFERENT key (e.g. by hand, or under the legacy MATRIMONY app)? ---------
-- Any row here for an id you are about to replay means a replay could pay it a second time under a new key: STOP and
-- decide with the owner. Replace the ids.
SELECT j.id, j.tenant_id, j.journal_type, j.app_code, j.idempotency_scope, j.idempotency_key, j.status, j.total_amount,
       j.subject_user_id, j.reference_type, j.reference_id, j.posted_at, j.description
FROM journal j
WHERE (j.reference_type = 'MATRIMONY_ONBOARDING_FEE' AND j.reference_id IN ('<profile-id-1>', '<profile-id-2>'))
   OR (j.reference_type = 'MATRIMONY_REFERRAL'        AND j.reference_id IN ('<referral-id-1>'))
   OR (j.journal_type = 'AGENT_COMMISSION'            AND j.reference_id IN ('<referred-user-id-1>'))
ORDER BY j.posted_at;

-- ---- C. Wallet app rows (the replay posts under app_code PASUPU_KUMKUMA_MATRIMONY_APP) -------------------------------
-- It must exist, be enabled and (for referral grants) be allowed to issue. A legacy 'MATRIMONY' row kept by migration V8
-- only means old data still points at it; the replay does not use it.
SELECT * FROM wallet_app ORDER BY app_code;

-- ---- D. BEFORE snapshot of what the replay changes (run again after; the difference must equal the posted amounts) ---
-- D1 collectors' cash in hand and the app revenue account
SELECT owner_type, owner_id, account_type, app_code, balance
FROM ledger_account
WHERE account_type IN ('COLLECTOR_CASH', 'SYS_APP_REVENUE')
  AND (owner_id IN ('<collector-user-id-1>') OR owner_type = 'SYSTEM')
ORDER BY account_type, owner_id;
-- D2 referrers' customer wallets (referral grants)
SELECT owner_id, account_type, app_code, balance
FROM ledger_account
WHERE owner_type = 'CUSTOMER' AND owner_id IN ('<referrer-user-id-1>')
ORDER BY owner_id;

-- ---- E. AFTER the replay: the journals it created, with their balanced ledger entries ----------------------------------
SELECT j.id, j.journal_type, j.idempotency_key, j.total_amount, j.status, j.posted_at,
       e.direction, e.amount, e.balance_after, a.account_type, a.owner_id
FROM journal j
JOIN ledger_entry e ON e.journal_id = j.id
JOIN ledger_account a ON a.id = e.account_id
WHERE j.idempotency_key LIKE 'MATRIMONY:%' AND j.posted_at > now() - interval '1 day'
ORDER BY j.posted_at, j.id, e.direction;
