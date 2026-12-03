-- Meeting reminders and the agent response-time SLA of broker-led proposals. Additive only.
ALTER TABLE franchise_proposals
  ADD COLUMN IF NOT EXISTS meeting_reminder_sent_at timestamptz NULL,
  ADD COLUMN IF NOT EXISTS first_response_due_at timestamptz NULL,
  ADD COLUMN IF NOT EXISTS sla_breach_notified_at timestamptz NULL;
CREATE INDEX IF NOT EXISTS idx_franchise_proposals_stage_meeting ON franchise_proposals (stage, meeting_at);
CREATE INDEX IF NOT EXISTS idx_franchise_proposals_stage_due ON franchise_proposals (stage, first_response_due_at);
