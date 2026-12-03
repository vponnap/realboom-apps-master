-- Removes the three apps V1 seeded (MATRIMONY, BESTRIDE, FOOD) so that only the apps an administrator configures through
-- "Wallet administration > Apps > Add app" are listed. Money data is never lost or orphaned:
--
--   1. For each seeded app, its auto-created SYSTEM ledger accounts (SYS-ISSUANCE-<APP>, SYS-REV-<APP>, ...) are deleted
--      only when they have a zero balance and NO row anywhere points at them (no ledger entry, lot, hold or summary row;
--      discovered from the foreign keys to ledger_account plus every *account_id column).
--   2. The app row is then deleted only when NO row anywhere carries its code: every foreign key to wallet_app plus every
--      column named app_code / *_app_code in this schema (journals, ledger entries, lots, allocations, holds, summaries,
--      agent links, commission rules, cash handovers, alerts, treasury ...), found generically so a later table is covered.
--   3. An app that is still referenced is kept, with a NOTICE naming it and what references it. The migration never fails
--      because of that; an operator can switch such an app off (Enabled) on the Apps screen.
--
-- Fresh installs (no data) end with no apps at all. The block is idempotent: running it again changes nothing.

DO $$
DECLARE
    seeded_app   TEXT;
    acct         RECORD;
    ref          RECORD;
    referenced   BOOLEAN;
    used_by      TEXT;
BEGIN
    -- Serialise with postings for the few milliseconds this takes: a posting reads wallet_app (AppPolicy) and writes
    -- ledger_account in one transaction, so nothing can start using an app between the checks and the delete.
    LOCK TABLE wallet_app IN ACCESS EXCLUSIVE MODE;
    LOCK TABLE ledger_account IN SHARE ROW EXCLUSIVE MODE;

    FOREACH seeded_app IN ARRAY ARRAY['BESTRIDE', 'FOOD', 'MATRIMONY'] LOOP
        CONTINUE WHEN NOT EXISTS (SELECT 1 FROM wallet_app WHERE app_code = seeded_app);

        -- 1. Unused, empty per-app SYSTEM accounts go first (they would otherwise hold the app through their FK).
        FOR acct IN
            SELECT id, account_no FROM ledger_account
            WHERE app_code = seeded_app AND owner_type = 'SYSTEM' AND balance = 0
        LOOP
            referenced := FALSE;
            FOR ref IN
                SELECT DISTINCT n.nspname AS schema_name, c.relname AS table_name, a.attname AS column_name
                FROM pg_constraint k
                JOIN pg_class c ON c.oid = k.conrelid
                JOIN pg_namespace n ON n.oid = c.relnamespace
                JOIN pg_attribute a ON a.attrelid = k.conrelid AND a.attnum = k.conkey[1]
                WHERE k.contype = 'f' AND k.confrelid = 'ledger_account'::regclass
                UNION
                SELECT col.table_schema, col.table_name, col.column_name
                FROM information_schema.columns col
                JOIN information_schema.tables t
                  ON t.table_schema = col.table_schema AND t.table_name = col.table_name AND t.table_type = 'BASE TABLE'
                WHERE col.table_schema = current_schema()
                  AND col.table_name <> 'ledger_account'
                  AND col.data_type = 'uuid'
                  AND (col.column_name = 'account_id' OR col.column_name LIKE '%\_account\_id')
            LOOP
                EXECUTE format('SELECT EXISTS (SELECT 1 FROM %I.%I WHERE %I = $1)',
                               ref.schema_name, ref.table_name, ref.column_name)
                    INTO referenced USING acct.id;
                EXIT WHEN referenced;
            END LOOP;

            IF NOT referenced THEN
                DELETE FROM ledger_account WHERE id = acct.id;
                RAISE NOTICE 'wallet: removed unused system account % of seeded app %', acct.account_no, seeded_app;
            END IF;
        END LOOP;

        -- 2. Anything still carrying the app code keeps the app.
        used_by := NULL;
        FOR ref IN
            SELECT DISTINCT n.nspname AS schema_name, c.relname AS table_name, a.attname AS column_name
            FROM pg_constraint k
            JOIN pg_class c ON c.oid = k.conrelid
            JOIN pg_namespace n ON n.oid = c.relnamespace
            JOIN pg_attribute a ON a.attrelid = k.conrelid AND a.attnum = k.conkey[1]
            WHERE k.contype = 'f' AND k.confrelid = 'wallet_app'::regclass
            UNION
            SELECT col.table_schema, col.table_name, col.column_name
            FROM information_schema.columns col
            JOIN information_schema.tables t
              ON t.table_schema = col.table_schema AND t.table_name = col.table_name AND t.table_type = 'BASE TABLE'
            WHERE col.table_schema = current_schema()
              AND col.table_name <> 'wallet_app'
              AND (col.column_name = 'app_code' OR col.column_name LIKE '%\_app\_code')
            ORDER BY 2, 3
        LOOP
            EXECUTE format('SELECT EXISTS (SELECT 1 FROM %I.%I WHERE %I = $1)',
                           ref.schema_name, ref.table_name, ref.column_name)
                INTO referenced USING seeded_app;
            IF referenced THEN
                used_by := concat_ws(', ', used_by, ref.table_name || '.' || ref.column_name);
            END IF;
        END LOOP;

        -- 3. Delete or keep.
        IF used_by IS NULL THEN
            DELETE FROM wallet_app WHERE app_code = seeded_app;
            RAISE NOTICE 'wallet: removed seeded app %', seeded_app;
        ELSE
            RAISE NOTICE 'wallet: kept seeded app % because it is still referenced by %', seeded_app, used_by;
        END IF;
    END LOOP;
END
$$;
