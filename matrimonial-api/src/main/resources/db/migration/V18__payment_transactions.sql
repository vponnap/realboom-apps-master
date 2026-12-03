-- One row per purchase attempt (subscription plan or credit pack) - see PaymentTransaction.

CREATE TABLE `payment_transactions` (
  `id` varchar(255) NOT NULL,
  `profile_id` varchar(255) NOT NULL,
  `type` enum('SUBSCRIPTION','CREDIT_PACK') NOT NULL,
  `reference_id` varchar(255) NOT NULL,
  `amount` decimal(15,2) NOT NULL,
  `currency` varchar(255) NOT NULL,
  `status` enum('CREATED','PENDING','SUCCEEDED','FAILED','CANCELLED','EXPIRED') NOT NULL,
  `gateway_type` enum('DEV_LOGGING','RAZORPAY','PAYU','TOUCAN') NOT NULL,
  `gateway_reference` varchar(255) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `IDX_payment_transactions_profile_id` (`profile_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
