-- One row per refunded payment - see Refund. The payment_transactions row stays SUCCEEDED;
-- this records what was sent back, by whom and why.

CREATE TABLE `refunds` (
  `id` varchar(255) NOT NULL,
  `payment_transaction_id` varchar(255) NOT NULL,
  `profile_id` varchar(255) NOT NULL,
  `amount` decimal(15,2) NOT NULL,
  `currency` varchar(255) NOT NULL,
  `status` enum('PENDING','SUCCEEDED','FAILED') NOT NULL,
  `issued_by_user_id` varchar(255) NOT NULL,
  `reason` varchar(1000) NOT NULL,
  `gateway_reference` varchar(255) DEFAULT NULL,
  `entitlement_outcome` varchar(1000) DEFAULT NULL,
  `failure_reason` varchar(1000) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_refunds_payment_transaction_id` (`payment_transaction_id`),
  KEY `IDX_refunds_profile_id` (`profile_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
