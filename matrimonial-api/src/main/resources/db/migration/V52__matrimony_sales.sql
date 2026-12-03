-- Matrimony sales posted to the Wallet-only ledger as SALE journals (docs/OPERATING_MODEL_DESIGN.md, section 6). One row per sale:
-- written when the sale happens and posted by a background job (app.sales-journal.enabled), so the table is the queue and a sale
-- is never lost while the franchise service or Wallet is down. event_id is the idempotency key of every call made for the sale.
-- Additive only: no existing table is changed.

CREATE TABLE `matrimony_sales` (
  `id` varchar(255) NOT NULL,
  `tenant_id` varchar(64) NOT NULL,
  `event_id` varchar(200) NOT NULL,
  `kind` varchar(30) NOT NULL,
  `source` varchar(20) NOT NULL,
  `reference_id` varchar(255) NOT NULL,
  `profile_id` varchar(255) NOT NULL,
  `customer_user_id` varchar(255),
  `collector_user_id` varchar(255),
  `operator_type` varchar(20),
  `franchise_id` varchar(64),
  `agent_user_id` varchar(255),
  `amount` decimal(15,2) NOT NULL,
  `currency` varchar(3) NOT NULL,
  `occurred_on` date NOT NULL,
  `status` varchar(20) NOT NULL,
  `attempts` int NOT NULL DEFAULT 0,
  `next_attempt_at` datetime(6),
  `last_error` varchar(500),
  `posted_at` datetime(6),
  `created_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  `version` bigint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_matrimony_sales_event_id` UNIQUE (`event_id`)
);
CREATE INDEX idx_matrimony_sales_tenant_id ON matrimony_sales (tenant_id);
CREATE INDEX idx_matrimony_sales_profile_id ON matrimony_sales (profile_id);
CREATE INDEX idx_matrimony_sales_status_next_attempt ON matrimony_sales (status, next_attempt_at, created_at);
