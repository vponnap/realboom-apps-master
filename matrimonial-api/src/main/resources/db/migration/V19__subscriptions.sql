-- Ops-managed subscription plan catalog and the resulting per-profile subscriptions - see
-- SubscriptionPlan/Subscription.

CREATE TABLE `subscription_plans` (
  `id` varchar(255) NOT NULL,
  `name` varchar(255) NOT NULL,
  `duration_days` int NOT NULL,
  `price` decimal(15,2) NOT NULL,
  `currency` varchar(255) NOT NULL,
  `active` bit(1) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `subscriptions` (
  `id` varchar(255) NOT NULL,
  `profile_id` varchar(255) NOT NULL,
  `plan_id` varchar(255) NOT NULL,
  `payment_transaction_id` varchar(255) NOT NULL,
  `started_at` datetime(6) NOT NULL,
  `expires_at` datetime(6) NOT NULL,
  `status` enum('ACTIVE','EXPIRED','CANCELLED') NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `IDX_subscriptions_profile_id` (`profile_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
