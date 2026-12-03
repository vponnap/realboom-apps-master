-- READ-ONLY. Run against the MATRIMONY database (PostgreSQL profile). Contains SELECT statements only.
-- Run it in a read-only session:  psql "<conn>" -v ON_ERROR_STOP=1 -c "SET default_transaction_read_only = on" -f 01_matrimony_candidates.sql
--
-- The matrimony database has NO "posted to wallet" flag, so these queries list every CANDIDATE (everything that should
-- have produced a wallet posting). Which candidates are really missing is decided by 02_wallet_check.sql on the wallet
-- database, using the idempotency_key column below. Replaying a candidate that is already posted is a no-op, but only
-- replay ids that 02 reports as missing.
--
-- If production runs the Mongo profile instead of PostgreSQL these tables do not exist; use the dry-run endpoint instead.

-- ============================================================================================================
-- Query 1: agent-collected offline onboarding fees (wallet call: POST /internal/offline-collections)
--   * only fees an AGENT collected are posted by the app ("... - collected by agent <userId>"); fees Ops records for
--     customers who paid the team directly ("paid to the team; ...") are never posted and are excluded here.
--   * profile_id  -> request id "offlineCollectionProfileIds" of the replay endpoint
--   * idempotency_key is exactly what the original code sent: MATRIMONY:OFFLINE_COLLECTION:<profile_id>
--   * a SUCCEEDED row means Ops settled it and may have overwritten the amount: compare with what the agent reported.
-- ============================================================================================================
SELECT t.profile_id,
       'MATRIMONY:OFFLINE_COLLECTION:' || t.profile_id                         AS idempotency_key,
       substring(t.gateway_reference FROM ' - collected by agent (\S+)$')       AS collector_user_id,
       split_part(t.gateway_reference, ' - ', 1)                                AS payment_mode,
       t.amount,
       t.currency,
       t.status,
       t.created_at,
       t.updated_at,
       t.id                                                                     AS payment_transaction_id,
       t.gateway_reference
FROM payment_transactions t
WHERE t.gateway_type = 'OFFLINE'
  AND t.type = 'ONBOARDING_FEE'
  AND t.status IN ('PENDING', 'SUCCEEDED')
  AND t.gateway_reference ~ ' - collected by agent \S+$'
ORDER BY t.created_at;

-- ============================================================================================================
-- Query 2: referral rewards owed but not recorded (wallet calls: POST /internal/agent-links + /internal/agent-activations
--          for an agent referral; POST /internal/grants for a customer referral)
--   * reward_credits IS NULL means the app never recorded a successful reward (it is only set after the wallet accepted).
--   * the referred customer must be ACTIVE: rewards are paid on activation, not at sign-up.
--   * referred_user_id -> request id "referredUserIds" of the replay endpoint
--   * idempotency_key: agent referral    MATRIMONY:ACTIVATION:<referred_user_id>
--                      customer referral MATRIMONY:REFERRAL:<referral_id>
--   * a customer referral is only paid while Operational Settings "customer referral reward credits" is above zero
--     (the replay reports SKIPPED otherwise).
-- ============================================================================================================
SELECT r.id                                                       AS referral_id,
       r.referred_user_id,
       CASE WHEN r.agent_user_id IS NOT NULL THEN 'AGENT' ELSE 'CUSTOMER' END AS referral_kind,
       r.agent_user_id,
       r.referrer_profile_id,
       p.user_id                                                  AS referrer_user_id,
       CASE WHEN r.agent_user_id IS NOT NULL
            THEN 'MATRIMONY:ACTIVATION:' || r.referred_user_id
            ELSE 'MATRIMONY:REFERRAL:' || r.id END                AS idempotency_key,
       u.account_status                                           AS referred_status,
       u.updated_at                                               AS referred_user_updated_at,
       r.created_at
FROM referrals r
JOIN users u ON u.id = r.referred_user_id
LEFT JOIN profiles p ON p.id = r.referrer_profile_id
WHERE r.reward_credits IS NULL
  AND u.account_status = 'ACTIVE'
  AND (r.agent_user_id IS NOT NULL OR r.referrer_profile_id IS NOT NULL)
ORDER BY r.created_at;
