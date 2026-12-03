-- Customers' ratings of their agents, and their complaints (franchise first, then HQ).
CREATE TABLE `agent_ratings` (
  `id` varchar(255) NOT NULL,
  `tenant_id` varchar(64) NOT NULL,
  `customer_user_id` varchar(255) NOT NULL,
  `agent_user_id` varchar(255) NOT NULL,
  `proposal_id` varchar(255) NULL,
  `score` int NOT NULL,
  `comment` varchar(1000) NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `IX_agent_ratings_agent` (`agent_user_id`, `created_at`),
  KEY `IX_agent_ratings_customer` (`customer_user_id`, `agent_user_id`)
);

CREATE TABLE `complaints` (
  `id` varchar(255) NOT NULL,
  `tenant_id` varchar(64) NOT NULL,
  `customer_user_id` varchar(255) NOT NULL,
  `agent_user_id` varchar(255) NULL,
  `franchise_id` varchar(64) NULL,
  `category` varchar(30) NOT NULL,
  `message` varchar(2000) NOT NULL,
  `status` varchar(20) NOT NULL,
  `franchise_due_at` datetime(6) NULL,
  `resolution` varchar(1000) NULL,
  `resolved_by_user_id` varchar(255) NULL,
  `escalated_at` datetime(6) NULL,
  `resolved_at` datetime(6) NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `IX_complaints_customer` (`customer_user_id`, `created_at`),
  KEY `IX_complaints_tenant_franchise` (`tenant_id`, `franchise_id`, `status`),
  KEY `IX_complaints_status_due` (`status`, `franchise_due_at`)
);
