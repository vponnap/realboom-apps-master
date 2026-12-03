# Runbook: Rollback

## Trigger Conditions
- Sustained 5xx increase after deployment.
- Critical endpoint regressions (report trigger/download failures).
- Data integrity risk detected.

## Steps
1. Stop new rollout immediately.
2. Redeploy last known good artifact.
3. Confirm rollback version via startup logs/build metadata.
4. Validate:
   - `/actuator/health`
   - key report endpoints
   - archival/audit read paths
5. Keep incident channel active until stability confirmed.

## Data Safety Checks
- Verify no partial migrations were applied.
- Check report metadata consistency for jobs created during failed release window.
- Capture affected job IDs for follow-up replay if required.
