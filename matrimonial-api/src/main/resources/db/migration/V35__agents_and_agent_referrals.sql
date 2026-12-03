-- Agents: a new AGENT role, and referrals that can be credited to an agent instead of a
-- customer profile. referrer_profile_id becomes optional (an agent has no profile);
-- reward_credits stays NULL until the referred customer is activated.

ALTER TABLE `user_roles`
  MODIFY COLUMN `role` enum('CUSTOMER','OPS','AGENT') DEFAULT NULL;

ALTER TABLE `referrals`
  MODIFY COLUMN `referrer_profile_id` varchar(255) NULL,
  ADD COLUMN `agent_user_id` varchar(255) NULL,
  ADD COLUMN `reward_credits` int NULL,
  ADD KEY `IX_referrals_agent_user_id` (`agent_user_id`);
