-- READ-ONLY. Step 2 of the wallet-ride repair (docs/runbooks/WALLET_RIDES_REPOST.md).
--
-- Run against the Rider_WalletService database (realboom_<env>_wallet). Lists every journal that charged or settled a ride
-- since a given day, keyed by the ride id, so it can be compared with wallet-rides-without-journal.sql (Ride database):
--   * SALE journals booked by the sales journal: reference_id = the sale's event id 'ride-completed:<rideId>';
--   * the older ride journals (RIDE_SETTLEMENT = wallet ride paid by the direct settlement, RIDE_CASH_SALE,
--     RIDE_GATEWAY_SALE): reference_type 'RIDE', reference_id = <rideId>.
-- A wallet ride counts as charged when it has a POSTED SALE or RIDE_SETTLEMENT journal here. REVERSED journals are listed too
-- (status column) so a refunded ride is not mistaken for a missing one.
--
-- Usage (psql; nothing is written). Use the same day as for the Ride query, a day or two earlier is safer (a ride is
-- booked when it is paid, which can be after the day it was created):
--   psql "$WALLET_DB_URL" -v since=2025-12-30 -v ON_ERROR_STOP=1 \
--        -f scripts/franchise-ledger/wallet-ride-journals.sql --csv -o journals.csv

BEGIN TRANSACTION READ ONLY;

SELECT CASE WHEN j.reference_id LIKE 'ride-completed:%'
            THEN substring(j.reference_id FROM length('ride-completed:') + 1)
            ELSE j.reference_id END   AS ride_id,
       j.reference_id,
       j.reference_type,
       j.tenant_id,
       j.journal_type,
       j.status,
       j.id                          AS journal_id,
       j.subject_user_id,
       j.total_amount,
       j.posted_at,
       j.idempotency_key
FROM journal j
WHERE j.posted_at >= CAST(:'since' AS DATE)
  AND (
        (j.journal_type = 'SALE' AND j.reference_id LIKE 'ride-completed:%')
     OR (j.journal_type IN ('RIDE_SETTLEMENT', 'RIDE_CASH_SALE', 'RIDE_GATEWAY_SALE') AND j.reference_type = 'RIDE')
      )
ORDER BY j.tenant_id, ride_id, j.posted_at;

ROLLBACK;
