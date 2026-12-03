-- One row per profile tracking the current boost expiry, plus PROFILE_BOOST as a new
-- purchasable credit type (Phase 4) - see ProfileBoost, DomainEnums.CreditType.

CREATE TABLE `profile_boosts` (
  `id` varchar(255) NOT NULL,
  `profile_id` varchar(255) NOT NULL,
  `boosted_until` datetime(6) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_profile_boosts_profile_id` (`profile_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE `credit_packs` MODIFY `credit_type` enum('CONTACT_REVEAL','EXTRA_INTEREST','PROFILE_BOOST') NOT NULL;
ALTER TABLE `credit_balances` MODIFY `credit_type` enum('CONTACT_REVEAL','EXTRA_INTEREST','PROFILE_BOOST') NOT NULL;
ALTER TABLE `credit_grants` MODIFY `credit_type` enum('CONTACT_REVEAL','EXTRA_INTEREST','PROFILE_BOOST') NOT NULL;
