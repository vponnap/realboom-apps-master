# Runbook: Deployment

## Preconditions
- Target profile config is available (`dev`, `qa`, `uat`, `proserv`).
- Mongo/Redis/Dremio endpoints are reachable.
- Required secrets are configured in environment variables.
- No active release-blocking SLO condition per `operational-resilience.md` (budget not exhausted, no sustained fast-burn alert).

## Steps
1. Build artifact:
   - `./gradlew clean build`
2. Verify startup checks in lower environment:
   - app starts
   - `/actuator/health` returns `UP`
   - `/api/v1/reports/api-docs` is accessible when enabled
3. Deploy with selected profile.
4. Smoke test:
   - auth/login path
   - one read endpoint
   - one report trigger endpoint
5. Observe logs and metrics for 15 minutes.
6. Confirm no new SLO alert threshold breach (availability, latency, trigger/job success) during the observation period.

## Post-Deployment Validation
- Error rate stable.
- No spike in `429` rate-limit errors except expected traffic bursts.
- Scheduler jobs and archival scheduler are healthy.
- SLO guardrails remain healthy after deployment (`operational-resilience.md`).
- Release evidence (build id, approver, commit, deploy timestamp) captured per `audit-compliance.md`.
