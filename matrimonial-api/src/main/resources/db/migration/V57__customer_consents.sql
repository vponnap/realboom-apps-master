-- A customer's consent per purpose (DPDP Act 2023): when, how and against which notice version it was given, who recorded it,
-- and when it was withdrawn. One row per customer and purpose; rows are never deleted.
CREATE TABLE `customer_consents` (
  `id` varchar(255) NOT NULL,
  `tenant_id` varchar(64) NOT NULL,
  `customer_user_id` varchar(255) NOT NULL,
  `purpose` varchar(40) NOT NULL,
  `notice_version` varchar(40) NOT NULL,
  `method` varchar(20) NOT NULL,
  `evidence_document_id` varchar(100) NULL,
  `otp_verified_at` datetime(6) NULL,
  `granted_at` datetime(6) NOT NULL,
  `recorded_by_user_id` varchar(255) NULL,
  `withdrawn_at` datetime(6) NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UX_cc_customer_purpose` (`customer_user_id`, `purpose`),
  KEY `IX_cc_tenant` (`tenant_id`)
);
