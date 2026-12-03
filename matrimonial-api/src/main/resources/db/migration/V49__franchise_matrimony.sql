-- Franchise (broker-led) matrimony: extra biodata, proposals between two customers, and the append-only log of proposal steps.
-- Additive only: no existing table is changed.

CREATE TABLE `franchise_biodata` (
  `id` varchar(255) NOT NULL,
  `profile_id` varchar(255) NOT NULL,
  `tenant_id` varchar(64) NOT NULL,
  `franchise_id` varchar(64),
  `land_acres` decimal(12,2),
  `land_details` varchar(500),
  `property_details` varchar(500),
  `employer` varchar(200),
  `job_sector` varchar(30),
  `job_location` varchar(200),
  `father_name` varchar(200),
  `father_occupation` varchar(200),
  `mother_name` varchar(200),
  `mother_occupation` varchar(200),
  `siblings` varchar(500),
  `native_place` varchar(200),
  `relatives` varchar(500),
  `expectations` varchar(1000),
  `birth_time` varchar(20),
  `birth_place` varchar(200),
  `horoscope_document_id` varchar(100),
  `consent_at` datetime(6),
  `consent_mode` varchar(30),
  `consent_evidence_document_id` varchar(100),
  `consent_recorded_by` varchar(100),
  `created_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  `version` bigint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  CONSTRAINT uk_franchise_biodata_profile_id UNIQUE (`profile_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;


CREATE TABLE `franchise_proposals` (
  `id` varchar(255) NOT NULL,
  `tenant_id` varchar(64) NOT NULL,
  `franchise_id` varchar(64) NOT NULL,
  `profile_a_id` varchar(255) NOT NULL,
  `profile_b_id` varchar(255) NOT NULL,
  `stage` varchar(30) NOT NULL,
  `meeting_at` datetime(6),
  `meeting_venue` varchar(300),
  `wedding_date` date,
  `decline_reason` varchar(500),
  `created_by` varchar(255) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  `version` bigint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE INDEX idx_franchise_proposals_tenant_id ON franchise_proposals (tenant_id);
CREATE INDEX idx_franchise_proposals_franchise_id ON franchise_proposals (franchise_id);
CREATE INDEX idx_franchise_proposals_profile_a_id ON franchise_proposals (profile_a_id);
CREATE INDEX idx_franchise_proposals_profile_b_id ON franchise_proposals (profile_b_id);
CREATE INDEX idx_franchise_proposals_stage ON franchise_proposals (stage);

CREATE TABLE `franchise_proposal_events` (
  `id` varchar(255) NOT NULL,
  `proposal_id` varchar(255) NOT NULL,
  `tenant_id` varchar(64) NOT NULL,
  `from_stage` varchar(30),
  `to_stage` varchar(30) NOT NULL,
  `actor_user_id` varchar(255) NOT NULL,
  `answered_by` varchar(30),
  `channel` varchar(30),
  `reason` varchar(500),
  `note` varchar(1000),
  `at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE INDEX idx_franchise_proposal_events_proposal_id ON franchise_proposal_events (proposal_id);
