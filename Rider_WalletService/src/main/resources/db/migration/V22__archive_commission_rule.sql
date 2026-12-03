-- The wallet holds no commission logic (docs/FRANCHISE_AUDIT.md section 3, docs/FRANCHISE_PLAN.md step 10): the disabled
-- agent-commission engine (commission_rule, CommissionCalculator, the /admin/commission-rules endpoints) is removed and
-- commission belongs to Rider_FranchiseService. The rules are kept, read-only, for history: AGENT_COMMISSION journals posted
-- before 2026-11-10 carry a snapshot of the rule they used in their metadata, and this table keeps the rules themselves.
--
-- Nothing reads or writes the table any more, so the parts that only served the engine are dropped: the lookup indexes and
-- the foreign key to wallet_app (an archive must not block changes to the app list). The rows, the primary key and the
-- check constraints stay as they were.

ALTER TABLE commission_rule RENAME TO commission_rule_archive;

DO $$
DECLARE
    fk RECORD;
BEGIN
    FOR fk IN SELECT conname FROM pg_constraint
              WHERE conrelid = 'commission_rule_archive'::regclass AND contype = 'f'
    LOOP
        EXECUTE format('ALTER TABLE commission_rule_archive DROP CONSTRAINT %I', fk.conname);
    END LOOP;
END $$;

DROP INDEX IF EXISTS idx_commission_rule_lookup;
DROP INDEX IF EXISTS idx_commission_rule_tenant_lookup;

ALTER INDEX IF EXISTS commission_rule_pkey RENAME TO commission_rule_archive_pkey;

ALTER TABLE commission_rule_archive ADD COLUMN archived_at TIMESTAMPTZ NOT NULL DEFAULT now();

COMMENT ON TABLE commission_rule_archive IS
    'Read-only archive of the removed wallet agent-commission rules (V22). Commission is owned by Rider_FranchiseService.';

-- Read-only from now on: any insert, update, delete or truncate is refused.
CREATE OR REPLACE FUNCTION commission_rule_archive_read_only() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'commission_rule_archive is read-only (the wallet holds no commission rules)';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_commission_rule_archive_read_only
    BEFORE INSERT OR UPDATE OR DELETE OR TRUNCATE ON commission_rule_archive
    FOR EACH STATEMENT EXECUTE FUNCTION commission_rule_archive_read_only();
