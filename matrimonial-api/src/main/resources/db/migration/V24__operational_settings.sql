-- App-wide, ops-editable business tunables (single row, like security_policy) - see
-- OperationalSettings/OperationalSettingsService. Replaces what used to be static
-- @ConfigurationProperties values (match-scoring weights, interest/boost/rate-limit rules,
-- active payment gateway, phone-OTP expiry, photo limits, digest batch cap).

CREATE TABLE `operational_settings` (
  `id` varchar(255) NOT NULL,
  `match_weight_age` double NOT NULL,
  `match_weight_location` double NOT NULL,
  `match_weight_community` double NOT NULL,
  `match_weight_education_profession` double NOT NULL,
  `match_weight_height` double NOT NULL,
  `match_weight_marital_status` double NOT NULL,
  `match_weight_income` double NOT NULL,
  `match_top_n` int NOT NULL,
  `match_candidate_pool_size` int NOT NULL,
  `interest_resend_cooldown_days` int NOT NULL,
  `interest_free_daily_limit` int NOT NULL,
  `boost_duration_hours` int NOT NULL,
  `rate_limit_register_ip_capacity` int NOT NULL,
  `rate_limit_register_ip_window_minutes` int NOT NULL,
  `rate_limit_register_email_capacity` int NOT NULL,
  `rate_limit_register_email_window_minutes` int NOT NULL,
  `rate_limit_login_ip_capacity` int NOT NULL,
  `rate_limit_login_ip_window_minutes` int NOT NULL,
  `rate_limit_login_email_capacity` int NOT NULL,
  `rate_limit_login_email_window_minutes` int NOT NULL,
  `rate_limit_phone_otp_capacity` int NOT NULL,
  `rate_limit_phone_otp_window_minutes` int NOT NULL,
  `active_payment_gateway_provider` enum('DEV_LOGGING','RAZORPAY','PAYU','TOUCAN') NOT NULL,
  `phone_otp_expiry_minutes` int NOT NULL,
  `max_photo_size_bytes` bigint NOT NULL,
  `max_photos_per_profile` int NOT NULL,
  `max_profiles_per_digest_run` int NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  `updated_by_user_id` varchar(255) NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
