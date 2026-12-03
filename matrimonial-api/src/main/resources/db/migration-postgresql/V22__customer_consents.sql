-- A customer's consent per purpose (DPDP Act 2023): when, how and against which notice version it was given, who recorded it,
-- and when it was withdrawn. One row per customer and purpose; rows are never deleted.
CREATE TABLE customer_consents (
  id varchar(255) NOT NULL,
  tenant_id varchar(64) NOT NULL,
  customer_user_id varchar(255) NOT NULL,
  purpose varchar(40) NOT NULL,
  notice_version varchar(40) NOT NULL,
  method varchar(20) NOT NULL,
  evidence_document_id varchar(100) NULL,
  otp_verified_at timestamptz NULL,
  granted_at timestamptz NOT NULL,
  recorded_by_user_id varchar(255) NULL,
  withdrawn_at timestamptz NULL,
  PRIMARY KEY (id)
);
CREATE UNIQUE INDEX ux_cc_customer_purpose ON customer_consents (customer_user_id, purpose);
CREATE INDEX ix_cc_tenant ON customer_consents (tenant_id);
