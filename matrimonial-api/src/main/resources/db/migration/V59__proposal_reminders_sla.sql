-- Meeting reminders and the agent response-time SLA of broker-led proposals. Additive only.
ALTER TABLE `franchise_proposals`
  ADD COLUMN `meeting_reminder_sent_at` datetime(6) NULL,
  ADD COLUMN `first_response_due_at` datetime(6) NULL,
  ADD COLUMN `sla_breach_notified_at` datetime(6) NULL;
CREATE INDEX idx_franchise_proposals_stage_meeting ON franchise_proposals (stage, meeting_at);
CREATE INDEX idx_franchise_proposals_stage_due ON franchise_proposals (stage, first_response_due_at);
