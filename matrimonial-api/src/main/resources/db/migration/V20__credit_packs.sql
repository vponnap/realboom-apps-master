-- Ops-managed one-time credit-pack catalog, the resulting per-profile balances, and the
-- fulfillment ledger that keeps confirmPurchase idempotent - see CreditPack/CreditBalance/CreditGrant.

CREATE TABLE `credit_packs` (
  `id` varchar(255) NOT NULL,
  `name` varchar(255) NOT NULL,
  `credit_type` enum('CONTACT_REVEAL','EXTRA_INTEREST') NOT NULL,
  `credit_amount` int NOT NULL,
  `price` decimal(15,2) NOT NULL,
  `currency` varchar(255) NOT NULL,
  `active` bit(1) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `credit_balances` (
  `id` varchar(255) NOT NULL,
  `profile_id` varchar(255) NOT NULL,
  `credit_type` enum('CONTACT_REVEAL','EXTRA_INTEREST') NOT NULL,
  `balance` int NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_credit_balances_profile_credit_type` (`profile_id`, `credit_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `credit_grants` (
  `id` varchar(255) NOT NULL,
  `profile_id` varchar(255) NOT NULL,
  `credit_type` enum('CONTACT_REVEAL','EXTRA_INTEREST') NOT NULL,
  `credit_amount` int NOT NULL,
  `payment_transaction_id` varchar(255) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_credit_grants_payment_transaction_id` (`payment_transaction_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
