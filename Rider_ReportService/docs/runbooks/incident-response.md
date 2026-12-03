# Runbook: Incident Response

## Severity Guidelines
- `SEV-1`: Production outage or data loss risk.
- `SEV-2`: Major degradation with workaround.
- `SEV-3`: Limited impact or non-critical failures.

## First 15 Minutes
1. Declare severity and incident owner.
2. Freeze deployments.
3. Check:
   - `/actuator/health`, `/actuator/metrics`
   - application logs with correlation IDs
   - dependency health (Mongo, Redis, Dremio)
   - active SLO burn-rate alerts and current error-budget consumption from `operational-resilience.md`
4. Communicate first status update.

## Diagnosis Checklist
- Auth failures rising?
- Rate-limit rejections rising unexpectedly?
- Report generation latency spikes?
- Archival scheduler failures?
- External delivery failures (S3/SFTP/SMTP/Mailgun)?

## Mitigations
- Disable non-critical schedulers if causing pressure.
- Reduce report trigger traffic via temporary limits.
- Route around failing dependency where fallback exists.
- Roll back if service-level objectives are not recoverable quickly.
- Freeze deployments if fast burn-rate alert is active for more than 30 minutes.

## Closure
- Capture timeline, root cause, and customer impact.
- Create action items with owners and due dates.
- Link follow-up PRs and runbook updates.
- Attach SLI/SLO graphs and error-budget impact summary from `operational-resilience.md`.
- If incident touched audit-relevant paths, capture evidence bundle per `audit-compliance.md`.
