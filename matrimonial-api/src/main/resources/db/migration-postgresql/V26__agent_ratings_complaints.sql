-- Customers' ratings of their agents, and their complaints (franchise first, then HQ).
CREATE TABLE agent_ratings (
  id varchar(255) NOT NULL,
  tenant_id varchar(64) NOT NULL,
  customer_user_id varchar(255) NOT NULL,
  agent_user_id varchar(255) NOT NULL,
  proposal_id varchar(255) NULL,
  score int NOT NULL,
  comment varchar(1000) NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (id)
);
CREATE INDEX ix_agent_ratings_agent ON agent_ratings (agent_user_id, created_at);
CREATE INDEX ix_agent_ratings_customer ON agent_ratings (customer_user_id, agent_user_id);

CREATE TABLE complaints (
  id varchar(255) NOT NULL,
  tenant_id varchar(64) NOT NULL,
  customer_user_id varchar(255) NOT NULL,
  agent_user_id varchar(255) NULL,
  franchise_id varchar(64) NULL,
  category varchar(30) NOT NULL,
  message varchar(2000) NOT NULL,
  status varchar(20) NOT NULL,
  franchise_due_at timestamptz NULL,
  resolution varchar(1000) NULL,
  resolved_by_user_id varchar(255) NULL,
  escalated_at timestamptz NULL,
  resolved_at timestamptz NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (id)
);
CREATE INDEX ix_complaints_customer ON complaints (customer_user_id, created_at);
CREATE INDEX ix_complaints_tenant_franchise ON complaints (tenant_id, franchise_id, status);
CREATE INDEX ix_complaints_status_due ON complaints (status, franchise_due_at);
