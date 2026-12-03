-- Richer partner preferences: height range, marital-status preference, income
-- floor/ceiling - all soft scoring inputs in MatchingService, not hard filters.

ALTER TABLE `preferences`
  ADD COLUMN `min_height_cm` int NULL,
  ADD COLUMN `max_height_cm` int NULL,
  ADD COLUMN `min_annual_income` bigint NULL,
  ADD COLUMN `max_annual_income` bigint NULL;

CREATE TABLE `preference_marital_statuses` (
  `preference_id` varchar(255) NOT NULL,
  `marital_status` enum('AWAITING_DIVORCE','DIVORCED','NEVER_MARRIED','WIDOWED') DEFAULT NULL,
  KEY `FK_preference_marital_statuses_preference_id` (`preference_id`),
  CONSTRAINT `FK_preference_marital_statuses_preference_id` FOREIGN KEY (`preference_id`) REFERENCES `preferences` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
