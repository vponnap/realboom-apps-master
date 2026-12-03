-- Which Rider_WorkflowService process reviews submissions of this type (a process key such as
-- 'generic-review' or 'onboarding-two-step-review'). NULL means the default, 'generic-review'.
ALTER TABLE onboarding_types ADD COLUMN workflow_process_key VARCHAR(100);
