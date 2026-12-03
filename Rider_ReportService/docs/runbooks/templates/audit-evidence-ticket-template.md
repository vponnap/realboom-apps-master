# Audit Evidence Ticket Template

## 1. Ticket Metadata

- Ticket ID:
- Request Type: `Internal Audit` | `External Audit` | `Regulatory` | `Incident Follow-up`
- Requested By:
- Request Date (UTC):
- Due Date (UTC):
- Owner:
- Reviewer:
- Approver:

## 2. Scope Definition

- Environment(s): `DEV` / `QA` / `UAT` / `PROSERV` / `PROD`
- Product/Module(s):
- Date Range (UTC):
- Control Domains:
  - [ ] Audit trail
  - [ ] Retention
  - [ ] Tamper-evidence
  - [ ] Access review
  - [ ] Change/deployment traceability
  - [ ] Incident linkage

## 3. Evidence Inventory

| Evidence Type | Source | Export Path | Exported By | Export Time (UTC) | Hash (SHA-256) |
| --- | --- | --- | --- | --- | --- |
| Report metadata |  |  |  |  |  |
| Audit logs |  |  |  |  |  |
| Archival correction history |  |  |  |  |  |
| Deployment records |  |  |  |  |  |
| Rollback records (if applicable) |  |  |  |  |  |
| Access review record |  |  |  |  |  |
| Incident records (if applicable) |  |  |  |  |  |

## 4. Tamper-Evidence Verification

- [ ] Stable identifiers verified on sampled records
- [ ] Actor + timestamp fields verified for mutable actions
- [ ] Correction version monotonicity verified
- [ ] No unauthorized direct DB mutation identified
- [ ] Evidence artifact checksums generated and stored

Sampling summary:
- Metadata sample size:
- Audit sample size:
- Correction sample size:
- Findings:

## 5. Access Review Section

Review cycle:
- [ ] Monthly privileged review
- [ ] Quarterly full review

Principal decisions:
| Principal | Current Role/Access | Last Activity | Decision (Keep/Revoke/Downgrade) | Change Ticket |
| --- | --- | --- | --- | --- |
|  |  |  |  |  |

Exceptions (temporary elevation):
| Principal | Exception Reason | Approved By | Expiry Date (UTC) | Tracking Ticket |
| --- | --- | --- | --- | --- |
|  |  |  |  |  |

## 6. Retention Compliance Check

- [ ] Retention windows verified against policy
- [ ] No premature deletions detected
- [ ] Any retention exception documented and approved

Exception details (if any):
- Exception ID:
- Evidence affected:
- Compensating control:
- Expiry date:

## 7. Incident/Release Linkage

- Related Release ID(s):
- Related Incident ID(s):
- Related PR/Commit references:
- Affected Job IDs (if applicable):

## 8. Sign-Off

- Prepared By:
- Prepared At (UTC):
- Reviewer Sign-Off:
- Reviewer Date (UTC):
- Approver Sign-Off:
- Approver Date (UTC):

## 9. Attachments

- [ ] Raw export files
- [ ] Hash report
- [ ] Access review sheet
- [ ] Incident/release evidence links
- [ ] Final compliance summary
