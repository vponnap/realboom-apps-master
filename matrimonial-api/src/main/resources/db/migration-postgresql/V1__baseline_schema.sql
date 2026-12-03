-- PostgreSQL baseline for the `postgresql` backend. This is the FINAL schema that the
-- MySQL migrations in db/migration (V1..V36) produce, written once in PostgreSQL syntax:
--   bit(1)        -> boolean            datetime(6) -> timestamptz (entities use java.time.Instant)
--   tinyint       -> smallint           enum(...)   -> varchar (entities use @Enumerated(STRING))
--   longblob      -> bytea              double      -> double precision
-- New schema changes for this backend go in V2__..., V3__... in this folder, and must be
-- mirrored in db/migration for the MySQL backend.

CREATE TABLE users (
  id varchar(255) NOT NULL,
  created_at timestamptz NOT NULL,
  email varchar(255) NOT NULL,
  google_id varchar(255) DEFAULT NULL,
  password_hash varchar(100) DEFAULT NULL,
  totp_enabled boolean NOT NULL,
  totp_secret varchar(512) DEFAULT NULL,
  updated_at timestamptz NOT NULL,
  verified boolean NOT NULL,
  account_status varchar(30) NOT NULL,
  tokens_valid_after timestamptz DEFAULT NULL,
  preferred_language varchar(10) NOT NULL,
  password_changed_at timestamptz NULL,
  last_login_at timestamptz NULL,
  last_failed_login_at timestamptz NULL,
  failed_login_attempts int NOT NULL DEFAULT 0,
  phone_number varchar(255) NULL,
  phone_verified boolean NOT NULL DEFAULT false,
  force_password_change boolean NOT NULL DEFAULT false,
  avatar_file_id varchar(255) NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_users_email UNIQUE (email),
  CONSTRAINT uk_users_google_id UNIQUE (google_id)
);

CREATE TABLE user_roles (
  user_id varchar(255) NOT NULL,
  role varchar(30) DEFAULT NULL,
  CONSTRAINT fk_user_roles_user_id FOREIGN KEY (user_id) REFERENCES users (id)
);
CREATE INDEX ix_user_roles_user_id ON user_roles (user_id);

CREATE TABLE profiles (
  id varchar(255) NOT NULL,
  about_me varchar(2000) DEFAULT NULL,
  annual_income bigint DEFAULT NULL,
  city varchar(100) DEFAULT NULL,
  community varchar(100) DEFAULT NULL,
  country varchar(100) DEFAULT NULL,
  created_at timestamptz NOT NULL,
  date_of_birth date NOT NULL,
  education varchar(100) DEFAULT NULL,
  full_name varchar(200) NOT NULL,
  gender smallint NOT NULL,
  height_cm int DEFAULT NULL,
  marital_status smallint NOT NULL,
  mother_tongue varchar(100) DEFAULT NULL,
  profession varchar(100) DEFAULT NULL,
  religion varchar(100) DEFAULT NULL,
  review_status varchar(30) NOT NULL,
  state varchar(100) DEFAULT NULL,
  updated_at timestamptz NOT NULL,
  user_id varchar(255) NOT NULL,
  body_type varchar(30) DEFAULT NULL,
  created_by varchar(30) DEFAULT NULL,
  diet varchar(30) DEFAULT NULL,
  family_type varchar(30) DEFAULT NULL,
  family_values varchar(30) DEFAULT NULL,
  gothram varchar(100) DEFAULT NULL,
  nakshatra varchar(100) DEFAULT NULL,
  referral_code varchar(255) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_profiles_user_id UNIQUE (user_id),
  CONSTRAINT uk_profiles_referral_code UNIQUE (referral_code),
  CONSTRAINT profiles_chk_1 CHECK (gender BETWEEN 0 AND 1),
  CONSTRAINT profiles_chk_2 CHECK (height_cm <= 272 AND height_cm >= 50),
  CONSTRAINT profiles_chk_3 CHECK (marital_status BETWEEN 0 AND 3)
);

CREATE TABLE profile_photo_ids (
  profile_id varchar(255) NOT NULL,
  photo_id varchar(255) DEFAULT NULL,
  position int NOT NULL,
  PRIMARY KEY (profile_id, position),
  CONSTRAINT fk_profile_photo_ids_profile_id FOREIGN KEY (profile_id) REFERENCES profiles (id)
);

CREATE TABLE preferences (
  id varchar(255) NOT NULL,
  created_at timestamptz NOT NULL,
  max_age int NOT NULL,
  min_age int NOT NULL,
  profile_id varchar(255) NOT NULL,
  updated_at timestamptz NOT NULL,
  min_height_cm int NULL,
  max_height_cm int NULL,
  min_annual_income bigint NULL,
  max_annual_income bigint NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_preferences_profile_id UNIQUE (profile_id),
  CONSTRAINT preferences_chk_1 CHECK (max_age >= 18),
  CONSTRAINT preferences_chk_2 CHECK (min_age >= 18)
);

CREATE TABLE preference_communities (
  preference_id varchar(255) NOT NULL,
  community varchar(255) DEFAULT NULL,
  CONSTRAINT fk_preference_communities_preference_id FOREIGN KEY (preference_id) REFERENCES preferences (id)
);
CREATE INDEX ix_preference_communities_preference_id ON preference_communities (preference_id);

CREATE TABLE preference_diets (
  preference_id varchar(255) NOT NULL,
  diet varchar(30) DEFAULT NULL,
  CONSTRAINT fk_preference_diets_preference_id FOREIGN KEY (preference_id) REFERENCES preferences (id)
);
CREATE INDEX ix_preference_diets_preference_id ON preference_diets (preference_id);

CREATE TABLE preference_education (
  preference_id varchar(255) NOT NULL,
  education varchar(255) DEFAULT NULL,
  CONSTRAINT fk_preference_education_preference_id FOREIGN KEY (preference_id) REFERENCES preferences (id)
);
CREATE INDEX ix_preference_education_preference_id ON preference_education (preference_id);

CREATE TABLE preference_locations (
  preference_id varchar(255) NOT NULL,
  location varchar(255) DEFAULT NULL,
  CONSTRAINT fk_preference_locations_preference_id FOREIGN KEY (preference_id) REFERENCES preferences (id)
);
CREATE INDEX ix_preference_locations_preference_id ON preference_locations (preference_id);

CREATE TABLE preference_professions (
  preference_id varchar(255) NOT NULL,
  profession varchar(255) DEFAULT NULL,
  CONSTRAINT fk_preference_professions_preference_id FOREIGN KEY (preference_id) REFERENCES preferences (id)
);
CREATE INDEX ix_preference_professions_preference_id ON preference_professions (preference_id);

CREATE TABLE preference_marital_statuses (
  preference_id varchar(255) NOT NULL,
  marital_status varchar(30) DEFAULT NULL,
  CONSTRAINT fk_preference_marital_statuses_preference_id FOREIGN KEY (preference_id) REFERENCES preferences (id)
);
CREATE INDEX ix_preference_marital_statuses_preference_id ON preference_marital_statuses (preference_id);

CREATE TABLE privacy_settings (
  id varchar(255) NOT NULL,
  contact_info_visibility smallint NOT NULL,
  created_at timestamptz NOT NULL,
  full_profile_visibility smallint NOT NULL,
  profile_id varchar(255) NOT NULL,
  updated_at timestamptz NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_privacy_settings_profile_id UNIQUE (profile_id),
  CONSTRAINT privacy_settings_chk_1 CHECK (contact_info_visibility BETWEEN 0 AND 2),
  CONSTRAINT privacy_settings_chk_2 CHECK (full_profile_visibility BETWEEN 0 AND 2)
);

CREATE TABLE profile_reviews (
  id varchar(255) NOT NULL,
  created_at timestamptz NOT NULL,
  notes varchar(1000) DEFAULT NULL,
  profile_id varchar(255) NOT NULL,
  reviewed_at timestamptz NOT NULL,
  reviewer_user_id varchar(255) NOT NULL,
  status varchar(30) NOT NULL,
  PRIMARY KEY (id)
);

CREATE TABLE blocks (
  id varchar(255) NOT NULL,
  blocked_profile_id varchar(255) NOT NULL,
  blocker_profile_id varchar(255) NOT NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (id)
);

CREATE TABLE conversations (
  id varchar(255) NOT NULL,
  created_at timestamptz NOT NULL,
  profileaid varchar(255) NOT NULL,
  profilebid varchar(255) NOT NULL,
  PRIMARY KEY (id)
);

CREATE TABLE device_tokens (
  id varchar(255) NOT NULL,
  platform varchar(30) NOT NULL,
  registered_at timestamptz NOT NULL,
  token varchar(255) NOT NULL,
  user_id varchar(255) NOT NULL,
  PRIMARY KEY (id)
);

CREATE TABLE email_verification_tokens (
  id varchar(255) NOT NULL,
  created_at timestamptz NOT NULL,
  expires_at timestamptz NOT NULL,
  token varchar(255) NOT NULL,
  used boolean NOT NULL,
  user_id varchar(255) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_email_verification_tokens_token UNIQUE (token)
);

CREATE TABLE interests (
  id varchar(255) NOT NULL,
  created_at timestamptz NOT NULL,
  receiver_profile_id varchar(255) NOT NULL,
  sender_profile_id varchar(255) NOT NULL,
  status smallint NOT NULL,
  updated_at timestamptz NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT interests_chk_1 CHECK (status BETWEEN 0 AND 2)
);

CREATE TABLE media (
  id varchar(255) NOT NULL,
  content bytea NOT NULL,
  content_type varchar(255) NOT NULL,
  created_at timestamptz NOT NULL,
  owner_id varchar(255) NOT NULL,
  size_bytes bigint NOT NULL,
  verified boolean NOT NULL DEFAULT false,
  verified_at timestamptz NULL,
  verified_by_user_id varchar(255) NULL,
  PRIMARY KEY (id)
);

CREATE TABLE messages (
  id varchar(255) NOT NULL,
  content varchar(2000) NULL,
  conversation_id varchar(255) NOT NULL,
  read_at timestamptz DEFAULT NULL,
  sender_profile_id varchar(255) NOT NULL,
  sent_at timestamptz NOT NULL,
  deleted_at timestamptz NULL,
  attachment_file_ref varchar(255) DEFAULT NULL,
  attachment_content_type varchar(255) DEFAULT NULL,
  attachment_file_name varchar(255) DEFAULT NULL,
  attachment_size_bytes bigint DEFAULT NULL,
  PRIMARY KEY (id)
);
CREATE INDEX idx_messages_attachment_file_ref ON messages (attachment_file_ref);

CREATE TABLE platform_config_options (
  id varchar(255) NOT NULL,
  active boolean NOT NULL,
  category varchar(30) NOT NULL,
  created_at timestamptz NOT NULL,
  display_order int NOT NULL,
  updated_at timestamptz NOT NULL,
  value varchar(100) NOT NULL,
  PRIMARY KEY (id)
);

CREATE TABLE referrals (
  id varchar(255) NOT NULL,
  code varchar(255) NOT NULL,
  created_at timestamptz NOT NULL,
  referred_user_id varchar(255) NOT NULL,
  referrer_profile_id varchar(255) NULL,
  agent_user_id varchar(255) NULL,
  reward_credits int NULL,
  PRIMARY KEY (id)
);
CREATE INDEX ix_referrals_agent_user_id ON referrals (agent_user_id);

CREATE TABLE reports (
  id varchar(255) NOT NULL,
  created_at timestamptz NOT NULL,
  notes varchar(2000) DEFAULT NULL,
  reason varchar(30) NOT NULL,
  reported_profile_id varchar(255) NOT NULL,
  reporter_profile_id varchar(255) NOT NULL,
  resolution_notes varchar(2000) DEFAULT NULL,
  reviewed_at timestamptz DEFAULT NULL,
  reviewer_user_id varchar(255) DEFAULT NULL,
  status varchar(30) NOT NULL,
  enforcement_action varchar(20) NULL,
  PRIMARY KEY (id)
);

CREATE TABLE success_stories (
  id varchar(255) NOT NULL,
  created_at timestamptz NOT NULL,
  partner_profile_id varchar(255) NOT NULL,
  review_notes varchar(1000) DEFAULT NULL,
  reviewed_at timestamptz DEFAULT NULL,
  reviewer_user_id varchar(255) DEFAULT NULL,
  status varchar(30) NOT NULL,
  story varchar(5000) NOT NULL,
  submitter_profile_id varchar(255) NOT NULL,
  title varchar(200) NOT NULL,
  updated_at timestamptz NOT NULL,
  PRIMARY KEY (id)
);

CREATE TABLE rm_assignments (
  id varchar(255) NOT NULL,
  profile_id varchar(255) NOT NULL,
  ops_user_id varchar(255) NOT NULL,
  assigned_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_rm_assignments_profile_id UNIQUE (profile_id)
);

CREATE TABLE rm_notes (
  id varchar(255) NOT NULL,
  profile_id varchar(255) NOT NULL,
  ops_user_id varchar(255) NOT NULL,
  note varchar(2000) NOT NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (id)
);
CREATE INDEX idx_rm_notes_profile_id ON rm_notes (profile_id);

CREATE TABLE ops_notifications (
  id varchar(255) NOT NULL,
  type varchar(30) NOT NULL,
  message varchar(1000) NOT NULL,
  related_entity_id varchar(255) NOT NULL,
  "read" boolean NOT NULL DEFAULT false,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (id)
);
CREATE INDEX idx_ops_notifications_read ON ops_notifications ("read");

CREATE TABLE user_sessions (
  id varchar(255) NOT NULL,
  user_id varchar(255) NOT NULL,
  device varchar(255) NOT NULL,
  browser varchar(255) NOT NULL,
  ip_address varchar(255) NOT NULL,
  created_at timestamptz NOT NULL,
  last_active_at timestamptz NOT NULL,
  revoked boolean NOT NULL DEFAULT false,
  refresh_token_hash varchar(255) NULL,
  refresh_expires_at timestamptz NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_user_sessions_refresh_token_hash UNIQUE (refresh_token_hash)
);
CREATE INDEX idx_user_sessions_user_id ON user_sessions (user_id);

CREATE TABLE security_policy (
  id varchar(255) NOT NULL,
  session_timeout_minutes int NOT NULL,
  password_rotation_days int NOT NULL,
  updated_at timestamptz NOT NULL,
  updated_by_user_id varchar(255) NULL,
  force_password_change_on_first_login boolean NOT NULL DEFAULT false,
  totp_mandatory boolean NOT NULL DEFAULT false,
  PRIMARY KEY (id)
);

CREATE TABLE phone_otps (
  id varchar(255) NOT NULL,
  user_id varchar(255) NOT NULL,
  phone_number varchar(255) NOT NULL,
  code varchar(255) NOT NULL,
  expires_at timestamptz NOT NULL,
  used boolean NOT NULL DEFAULT false,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_phone_otps_user_id UNIQUE (user_id)
);

CREATE TABLE email_otps (
  id varchar(36) NOT NULL,
  user_id varchar(36) NOT NULL,
  code varchar(10) NOT NULL,
  expires_at timestamptz NOT NULL,
  used boolean NOT NULL DEFAULT false,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_email_otps_user_id UNIQUE (user_id)
);

CREATE TABLE mutual_matches (
  id varchar(255) NOT NULL,
  profile_a_id varchar(255) NOT NULL,
  profile_b_id varchar(255) NOT NULL,
  origin_interest_id varchar(255) NULL,
  status varchar(20) NOT NULL,
  created_at timestamptz NOT NULL,
  unmatched_at timestamptz NULL,
  unmatched_by_profile_id varchar(255) NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_mutual_matches_profile_pair UNIQUE (profile_a_id, profile_b_id)
);

CREATE TABLE favorites (
  id varchar(255) NOT NULL,
  profile_id varchar(255) NOT NULL,
  favorited_profile_id varchar(255) NOT NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_favorites_profile_pair UNIQUE (profile_id, favorited_profile_id)
);

CREATE TABLE profile_views (
  id varchar(255) NOT NULL,
  viewer_profile_id varchar(255) NOT NULL,
  viewed_profile_id varchar(255) NOT NULL,
  viewed_at timestamptz NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_profile_views_pair UNIQUE (viewer_profile_id, viewed_profile_id)
);

CREATE TABLE notification_preferences (
  id varchar(255) NOT NULL,
  user_id varchar(255) NOT NULL,
  updated_at timestamptz NOT NULL,
  new_interest_channel varchar(10) NULL,
  interest_accepted_channel varchar(10) NULL,
  new_match_channel varchar(10) NULL,
  new_message_channel varchar(10) NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_notification_preferences_user_id UNIQUE (user_id)
);

CREATE TABLE audit_logs (
  id varchar(255) NOT NULL,
  actor_user_id varchar(255) NOT NULL,
  action varchar(40) NOT NULL,
  entity_type varchar(40) NOT NULL,
  entity_id varchar(255) NOT NULL,
  details varchar(2000) NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (id)
);
CREATE INDEX ix_audit_logs_created_at ON audit_logs (created_at);

CREATE TABLE payment_transactions (
  id varchar(255) NOT NULL,
  profile_id varchar(255) NOT NULL,
  type varchar(30) NOT NULL,
  reference_id varchar(255) NOT NULL,
  amount numeric(15,2) NOT NULL,
  currency varchar(255) NOT NULL,
  status varchar(30) NOT NULL,
  gateway_type varchar(30) NOT NULL,
  gateway_reference varchar(255) DEFAULT NULL,
  created_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  PRIMARY KEY (id)
);
CREATE INDEX idx_payment_transactions_profile_id ON payment_transactions (profile_id);

CREATE TABLE subscription_plans (
  id varchar(255) NOT NULL,
  name varchar(255) NOT NULL,
  duration_days int NOT NULL,
  price numeric(15,2) NOT NULL,
  currency varchar(255) NOT NULL,
  active boolean NOT NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (id)
);

CREATE TABLE subscriptions (
  id varchar(255) NOT NULL,
  profile_id varchar(255) NOT NULL,
  plan_id varchar(255) NOT NULL,
  payment_transaction_id varchar(255) NOT NULL,
  started_at timestamptz NOT NULL,
  expires_at timestamptz NOT NULL,
  status varchar(30) NOT NULL,
  created_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  PRIMARY KEY (id)
);
CREATE INDEX idx_subscriptions_profile_id ON subscriptions (profile_id);

CREATE TABLE credit_packs (
  id varchar(255) NOT NULL,
  name varchar(255) NOT NULL,
  credit_type varchar(30) NOT NULL,
  credit_amount int NOT NULL,
  price numeric(15,2) NOT NULL,
  currency varchar(255) NOT NULL,
  active boolean NOT NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (id)
);

CREATE TABLE credit_balances (
  id varchar(255) NOT NULL,
  profile_id varchar(255) NOT NULL,
  credit_type varchar(30) NOT NULL,
  balance int NOT NULL,
  updated_at timestamptz NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_credit_balances_profile_credit_type UNIQUE (profile_id, credit_type)
);

CREATE TABLE credit_grants (
  id varchar(255) NOT NULL,
  profile_id varchar(255) NOT NULL,
  credit_type varchar(30) NOT NULL,
  credit_amount int NOT NULL,
  payment_transaction_id varchar(255) NOT NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_credit_grants_payment_transaction_id UNIQUE (payment_transaction_id)
);

CREATE TABLE contact_reveals (
  id varchar(255) NOT NULL,
  viewer_profile_id varchar(255) NOT NULL,
  viewed_profile_id varchar(255) NOT NULL,
  revealed_at timestamptz NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_contact_reveals_viewer_viewed UNIQUE (viewer_profile_id, viewed_profile_id)
);

CREATE TABLE profile_boosts (
  id varchar(255) NOT NULL,
  profile_id varchar(255) NOT NULL,
  boosted_until timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_profile_boosts_profile_id UNIQUE (profile_id)
);

CREATE TABLE operational_settings (
  id varchar(255) NOT NULL,
  match_weight_age double precision NOT NULL,
  match_weight_location double precision NOT NULL,
  match_weight_community double precision NOT NULL,
  match_weight_education_profession double precision NOT NULL,
  match_weight_height double precision NOT NULL,
  match_weight_marital_status double precision NOT NULL,
  match_weight_income double precision NOT NULL,
  match_top_n int NOT NULL,
  match_candidate_pool_size int NOT NULL,
  interest_resend_cooldown_days int NOT NULL,
  interest_free_daily_limit int NOT NULL,
  boost_duration_hours int NOT NULL,
  rate_limit_register_ip_capacity int NOT NULL,
  rate_limit_register_ip_window_minutes int NOT NULL,
  rate_limit_register_email_capacity int NOT NULL,
  rate_limit_register_email_window_minutes int NOT NULL,
  rate_limit_login_ip_capacity int NOT NULL,
  rate_limit_login_ip_window_minutes int NOT NULL,
  rate_limit_login_email_capacity int NOT NULL,
  rate_limit_login_email_window_minutes int NOT NULL,
  rate_limit_phone_otp_capacity int NOT NULL,
  rate_limit_phone_otp_window_minutes int NOT NULL,
  active_payment_gateway_provider varchar(30) NOT NULL,
  phone_otp_expiry_minutes int NOT NULL,
  max_photo_size_bytes bigint NOT NULL,
  max_photos_per_profile int NOT NULL,
  max_profiles_per_digest_run int NOT NULL,
  updated_at timestamptz NOT NULL,
  updated_by_user_id varchar(255) NULL,
  auto_approve_profiles boolean NOT NULL DEFAULT false,
  onboarding_fee_amount numeric(15,2) NOT NULL DEFAULT 0,
  onboarding_fee_currency varchar(3) NOT NULL DEFAULT 'INR',
  agent_referral_reward_credits int NOT NULL DEFAULT 1,
  customer_referral_reward_credits int NOT NULL DEFAULT 0,
  PRIMARY KEY (id)
);

CREATE TABLE refunds (
  id varchar(255) NOT NULL,
  payment_transaction_id varchar(255) NOT NULL,
  profile_id varchar(255) NOT NULL,
  amount numeric(15,2) NOT NULL,
  currency varchar(255) NOT NULL,
  status varchar(30) NOT NULL,
  issued_by_user_id varchar(255) NOT NULL,
  reason varchar(1000) NOT NULL,
  gateway_reference varchar(255) DEFAULT NULL,
  entitlement_outcome varchar(1000) DEFAULT NULL,
  failure_reason varchar(1000) DEFAULT NULL,
  created_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_refunds_payment_transaction_id UNIQUE (payment_transaction_id)
);
CREATE INDEX idx_refunds_profile_id ON refunds (profile_id);

CREATE TABLE dismissed_suggestions (
  id varchar(255) NOT NULL,
  profile_id varchar(255) NOT NULL,
  dismissed_profile_id varchar(255) NOT NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_dismissed_suggestions_pair UNIQUE (profile_id, dismissed_profile_id)
);
CREATE INDEX idx_dismissed_suggestions_profile_id ON dismissed_suggestions (profile_id);
