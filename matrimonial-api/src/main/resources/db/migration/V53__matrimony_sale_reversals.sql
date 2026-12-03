-- Refunds of matrimony sales (docs/OPERATING_MODEL_DESIGN.md, section 6, part 4b). Additive only.
--
-- matrimony_sales gets two nullable columns:
--   refunded_amount  what a refund took off a sale before it was ever sent to the ledger (the sale is then posted for the rest, or
--                    CANCELLED when refunded in full);
--   first_sent_at    when the sale was first sent to the franchise ledger; from then on a refund waits for the sale to be POSTED and
--                    is posted as a reversal instead.
--
-- matrimony_sale_reversals is the queue of the reversals of refunded sales: one row per refund, written when Ops issues the refund
-- and posted by the same background job as the sales. event_id (MATRIMONY:SALE_REVERSAL:<refundId>) is the idempotency key of every
-- call made for it.

ALTER TABLE `matrimony_sales` ADD COLUMN `refunded_amount` decimal(15,2) NULL;
ALTER TABLE `matrimony_sales` ADD COLUMN `first_sent_at` datetime(6) NULL;

CREATE TABLE `matrimony_sale_reversals` (
  `id` varchar(255) NOT NULL,
  `tenant_id` varchar(64) NOT NULL,
  `event_id` varchar(200) NOT NULL,
  `sale_event_id` varchar(200) NOT NULL,
  `refund_id` varchar(255) NOT NULL,
  `payment_transaction_id` varchar(255),
  `amount` decimal(15,2) NOT NULL,
  `currency` varchar(3) NOT NULL,
  `status` varchar(30) NOT NULL,
  `attempts` int NOT NULL DEFAULT 0,
  `next_attempt_at` datetime(6),
  `last_error` varchar(500),
  `posted_at` datetime(6),
  `created_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  `version` bigint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT `uk_matrimony_sale_reversals_event_id` UNIQUE (`event_id`)
);
CREATE INDEX idx_matrimony_sale_reversals_tenant_id ON matrimony_sale_reversals (tenant_id);
CREATE INDEX idx_matrimony_sale_reversals_sale_event_id ON matrimony_sale_reversals (sale_event_id);
CREATE INDEX idx_matrimony_sale_reversals_status_next_attempt ON matrimony_sale_reversals (status, next_attempt_at, created_at);
