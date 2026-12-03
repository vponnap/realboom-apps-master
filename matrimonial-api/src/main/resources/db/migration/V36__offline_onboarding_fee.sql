-- Offline onboarding fee: a configurable amount (operational_settings) collected by hand, and
-- payment_transactions rows that record it without a gateway. NOT NULL DEFAULT keeps the
-- existing settings row valid: onboarding is free until an operator sets a fee.

ALTER TABLE `operational_settings`
  ADD COLUMN `onboarding_fee_amount` decimal(15,2) NOT NULL DEFAULT 0,
  ADD COLUMN `onboarding_fee_currency` varchar(3) NOT NULL DEFAULT 'INR',
  ADD COLUMN `agent_referral_reward_credits` int NOT NULL DEFAULT 1,
  ADD COLUMN `customer_referral_reward_credits` int NOT NULL DEFAULT 0;

ALTER TABLE `payment_transactions`
  MODIFY COLUMN `type` enum('SUBSCRIPTION','CREDIT_PACK','ONBOARDING_FEE') NOT NULL,
  MODIFY COLUMN `gateway_type` enum('DEV_LOGGING','RAZORPAY','PAYU','TOUCAN','OFFLINE') NOT NULL;
