-- READ-ONLY. Step 1 of the wallet-ride repair (docs/runbooks/WALLET_RIDES_REPOST.md).
--
-- Run against the Rider_RideService database (realboom_<env>_ride). Lists every wallet ride that Ride shows as paid
-- (status CLOSED or PAYMENT_COMPLETED) since a given day, with what is needed to re-post it to
-- Rider_FranchiseService /internal/ledger/postings. Compare the result with wallet-ride-journals.sql (Wallet database):
-- a ride listed here with no journal there was marked paid without the rider's wallet being charged
-- (docs/FRANCHISE_AUDIT.md, section 0).
--
-- Usage (psql; nothing is written):
--   psql "$RIDE_DB_URL" -v since=2026-01-01 -v ON_ERROR_STOP=1 \
--        -f scripts/franchise-ledger/wallet-rides-without-journal.sql --csv -o rides.csv
--
-- Columns:
--   event_id        the sale's event id, ride-completed:<rideId> (the Wallet SALE journal's reference_id and the posting's eventId)
--   gross           platform_fee + driver_share as stored on the ride (what the posting books); falls back to the fare when the
--                   split was never fixed (then re-check the split before re-posting)
--   franchise_id    operator_id of a FRANCHISE ride, empty for a company-run ride

BEGIN TRANSACTION READ ONLY;

SELECT r.id                                                         AS ride_id,
       'ride-completed:' || r.id                                    AS event_id,
       r.tenant_id,
       r.status,
       r.payment_status,
       r.payment_id,
       r.customer_id                                                AS payer_user_id,
       r.driver_id                                                  AS provider_user_id,
       r.operator_type,
       CASE WHEN r.operator_type = 'FRANCHISE' THEN r.operator_id END AS franchise_id,
       r.city_code,
       COALESCE(r.final_fare, r.estimated_fare)                     AS fare,
       COALESCE(r.final_fare_currency, r.estimated_fare_currency)   AS fare_currency,
       r.platform_fee,
       r.driver_share,
       CASE WHEN r.platform_fee IS NOT NULL AND r.driver_share IS NOT NULL
            THEN r.platform_fee + r.driver_share
            ELSE COALESCE(r.final_fare, r.estimated_fare) END       AS gross,
       (r.platform_fee IS NULL OR r.driver_share IS NULL)           AS split_missing,
       CAST(r.created_at AS DATE)                                   AS occurred_on,
       r.sale_posted_at,
       r.sale_post_attempts
FROM ride_requests r
WHERE lower(r.payment_method) = 'wallet'
  AND r.status IN ('CLOSED', 'PAYMENT_COMPLETED')
  AND r.created_at >= CAST(:'since' AS DATE)
  AND COALESCE(r.final_fare, r.estimated_fare, 0) > 0   -- a free ride moves no money and needs no journal
ORDER BY r.tenant_id, r.created_at, r.id;

ROLLBACK;
