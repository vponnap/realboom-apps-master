# Runbook: Audit and Compliance Evidence

## 1. Purpose

This runbook defines the operational policy for:
- audit evidence retention,
- tamper-evidence controls,
- periodic access reviews,
- and compliance proof collection for Report Hub.

Use this as the execution standard during audits, internal governance checks, and incident follow-up.

## 2. Scope

Applies to:
- report execution metadata (`ReportsMetadata` and execution steps),
- audit logs (`AuditLogEntry` and lifecycle audit events),
- archival correction history,
- security and privileged access evidence,
- release/change traceability evidence.

## 3. Retention Policy

Retention baselines (minimum):

| Evidence Type | Minimum Retention | Storage Tier | Notes |
| --- | --- | --- | --- |
| Report execution metadata | 365 days | Hot + archive | Includes status, failure code/reason, timings, actor context |
| Audit logs | 365 days | Hot + archive | Includes create/update/delete and lifecycle actions |
| Archival correction history | 7 years | Archive/cold | Regulatory traceability of corrected fields |
| Deployment and rollback evidence | 180 days | Artifact/log store | Build id, commit, approver, timestamp |
| Access review records | 2 years | Controlled docs store | Reviewer, approver, decisions, ticket links |

Policy rules:
1. Do not delete in-scope evidence before retention windows expire.
2. Time-sync must be consistent across systems (UTC timestamps preferred in evidence artifacts).
3. Retention overrides require written approval from Security + Product owner and ticket reference.

## 4. Tamper-Evidence Policy

Required controls:
1. Audit and metadata records are append/update tracked with immutable identifiers.
2. Production evidence stores must block direct ad-hoc mutation outside approved service APIs.
3. Changes to audit-relevant records require actor identity and timestamp capture.
4. Archive correction events must preserve correction version history.
5. Exported evidence bundles must include checksum (SHA-256) and generation timestamp.

Operational verification checklist (monthly):
1. Sample 20 random audit records and verify:
   - stable id exists,
   - created/updated timestamps present,
   - actor/user context exists for mutable actions.
2. Sample 10 correction records and verify correction version monotonic increase.
3. Verify no direct DB update tickets bypassed service/API control without security approval.
4. Generate evidence export checksum and store it in audit tracking ticket.

## 5. Access Review Process

Frequency:
- Monthly for privileged/service accounts.
- Quarterly for all user roles with Report Hub write/admin capabilities.

Roles:
- Reviewer: Engineering manager or delegated module owner.
- Approver: Security or Compliance owner.
- Executor: DevOps/SRE for access changes.

Process steps:
1. Extract current access list (users, roles, service accounts, permissions, environment scope).
2. Classify each principal:
   - business owner,
   - required access level,
   - last activity date.
3. Identify exceptions:
   - inactive users,
   - stale service accounts,
   - excessive privileges (write/admin not required).
4. Approve or revoke access with ticketed changes.
5. Store review artifact with:
   - reviewer/approver names,
   - date/time,
   - principal-level decisions,
   - ticket references,
   - before/after entitlement snapshot.

Mandatory outputs per cycle:
- Signed review sheet.
- Change tickets for revocations/downgrades.
- Exception register for temporary elevated access with expiry date.

## 6. Evidence Collection SOP

For each audit/compliance request:
1. Create an evidence ticket and define date range and controls requested.
   - Use template: `docs/runbooks/templates/audit-evidence-ticket-template.md`
2. Export:
   - report metadata sample,
   - audit logs,
   - correction history,
   - deployment/rollback records,
   - access review records.
3. Hash each export artifact and record checksums in ticket.
4. Store bundle in controlled repository/location with read-only access.
5. Record responder and reviewer sign-off in ticket.

## 7. Incident and Change Linkage

When incidents or releases affect audit scope:
1. Link incident ID and release ID to evidence ticket.
2. Preserve impacted job IDs and affected product/module scope.
3. Ensure post-incident action items include required control updates.

## 8. Compliance Cadence and Ownership

Cadence:
- Monthly: tamper-evidence verification + privileged access review.
- Quarterly: full access review + control health summary.
- Annually: policy baseline review and retention table update.

Ownership:
- Engineering: execution and data extraction.
- DevOps/SRE: storage controls and operational evidence integrity.
- Security/Compliance: control approval and exceptions.

## 9. Exceptions and Escalation

Escalate to Security immediately if:
- evidence integrity is unverifiable,
- unauthorized evidence mutation is detected,
- required logs/metadata are missing inside retention window,
- review cycle is missed by more than 5 business days.

Document every exception with:
- impact,
- compensating control,
- expiry date,
- approver.
