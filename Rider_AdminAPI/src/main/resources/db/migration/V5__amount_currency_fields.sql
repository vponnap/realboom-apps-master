-- Money stage 2: every stored amount carries its currency (ISO 4217) next to it.
-- Postgres mode keeps each Admin document as jsonb (V1), so the currency is a sibling field "<field>Currency" inside doc,
-- the same field the Mongo documents get. The amounts themselves are already jsonb numbers (exact decimals), so no type
-- change is needed here; the Java models now hold them as BigDecimal.
--
-- 1. Backfill: every document whose amount is set gets "<field>Currency": "INR" (the currency all amounts were taken in so
--    far); a document whose amount is absent or null gets no currency.
-- 2. Check: from now on an amount and its currency are set together, and a currency is a three-letter upper-case code.
--    The document stores fill the currency from rider.admin.currency (default INR) on every save.
--
-- Not here: ride_requests and fare_configs (owned by Rider_RideService / Rider_PricingService in this mode, reached through
-- their APIs); the Mongo collections (old documents without a currency are read as INR, the next save writes it).

DO $$
DECLARE
    amount record;
BEGIN
    FOR amount IN
        SELECT * FROM (VALUES
            ('drivers',           'totalEarnings'),
            ('vendors',           'totalEarnings'),
            ('refund_requests',   'amount'),
            ('driver_earnings',   'grossAmount'),
            ('driver_earnings',   'platformCommission'),
            ('driver_earnings',   'gstAmount'),
            ('driver_earnings',   'netPayable'),
            ('vendor_earnings',   'grossAmount'),
            ('vendor_earnings',   'platformCommission'),
            ('vendor_earnings',   'gstAmount'),
            ('vendor_earnings',   'netPayable'),
            ('earnings_disputes', 'claimedAmount'),
            ('invoices',          'subtotal'),
            ('invoices',          'gstAmount'),
            ('invoices',          'totalAmount'),
            ('payout_batches',    'totalAmount'),
            ('payout_items',      'amount')
        ) AS t(table_name, field)
    LOOP
        -- Backfill INR next to a set amount; drop a stray currency next to an absent/null amount.
        EXECUTE format(
            'UPDATE %I SET doc = doc || jsonb_build_object(%L, %L) '
            'WHERE coalesce(jsonb_typeof(doc -> %L), ''null'') <> ''null'' '
            '  AND coalesce(jsonb_typeof(doc -> %L), ''null'') = ''null''',
            amount.table_name, amount.field || 'Currency', 'INR', amount.field, amount.field || 'Currency');
        EXECUTE format(
            'UPDATE %I SET doc = doc - %L '
            'WHERE coalesce(jsonb_typeof(doc -> %L), ''null'') = ''null'' AND doc ? %L',
            amount.table_name, amount.field || 'Currency', amount.field, amount.field || 'Currency');

        -- Amount and currency together; the currency an ISO 4217 code.
        EXECUTE format(
            'ALTER TABLE %I ADD CONSTRAINT %I CHECK ('
            '(coalesce(jsonb_typeof(doc -> %L), ''null'') = ''null'') = (coalesce(jsonb_typeof(doc -> %L), ''null'') = ''null'') '
            'AND coalesce((doc ->> %L) ~ ''^[A-Z]{3}$'', true))',
            amount.table_name,
            lower('ck_' || amount.table_name || '_' || amount.field || '_currency'),
            amount.field, amount.field || 'Currency', amount.field || 'Currency');
    END LOOP;
END $$;
