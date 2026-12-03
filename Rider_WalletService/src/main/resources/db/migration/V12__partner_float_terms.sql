-- Terms of a partner's or franchise agent's prepaid float, kept beside the ledger account (AGENT_FLOAT accounts are reused for
-- partners): the minimum-balance alert threshold and who set the credit limit, when and why. The credit limit itself and the
-- balance stay on ledger_account (balance >= -credit_limit is enforced there). Nothing existing is changed or read by this migration.
CREATE TABLE float_terms (
    account_id         UUID          PRIMARY KEY REFERENCES ledger_account (id),
    tenant_id          VARCHAR(64)   NOT NULL,
    alert_threshold    NUMERIC(18,2) NULL,
    credit_limit_set_by     VARCHAR(64)  NULL,
    credit_limit_set_at     TIMESTAMPTZ  NULL,
    credit_limit_reason     VARCHAR(500) NULL,
    updated_at         TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_float_terms_threshold CHECK (alert_threshold IS NULL OR alert_threshold >= 0)
);
CREATE INDEX idx_float_terms_tenant_threshold ON float_terms (tenant_id) WHERE alert_threshold IS NOT NULL;
