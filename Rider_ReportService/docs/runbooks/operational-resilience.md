# Runbook: Operational Resilience (SLO, SLI, Error Budget, Alerts)

## 1. Purpose

This runbook defines production resilience standards for Report Hub:
- service level indicators (SLIs),
- service level objectives (SLOs),
- error budget policy,
- and mandatory alert thresholds.

Use this document as the source of truth for release gating, incident response, and on-call operations.

## 2. Scope

Applies to production traffic and critical report workflows:
- API request handling,
- report trigger operations,
- report job creation operations,
- dependency availability (Redis and Dremio connection path).

## 3. SLI Definitions

All SLO windows are rolling 28-day windows unless noted otherwise.

| SLI | Definition | Prometheus Query |
| --- | --- | --- |
| API availability | Non-5xx response ratio for non-actuator endpoints | `1 - (sum(rate(http_server_requests_seconds_count{status=~"5..",uri!~".*actuator.*"}[5m])) / sum(rate(http_server_requests_seconds_count{uri!~".*actuator.*"}[5m])))` |
| API latency | p95 response latency for non-actuator endpoints | `histogram_quantile(0.95, sum(rate(http_server_requests_seconds_bucket{uri!~".*actuator.*"}[5m])) by (le)) * 1000` |
| Report trigger success ratio | Success outcomes / all outcomes for trigger flow | `sum(rate(reports_report_trigger_total{outcome="success"}[5m])) / sum(rate(reports_report_trigger_total[5m]))` |
| Report job create success ratio | Success outcomes / all outcomes for job create flow | `sum(rate(reports_report_job_create_total{outcome="success"}[5m])) / sum(rate(reports_report_job_create_total[5m]))` |

Guardrail indicators (non-SLO, mandatory alerting):
- `reports_redis_up`
- `reports_db_connection_create_failed_total`
- readiness/liveness health status

## 4. SLO Targets

| SLO | Target | Window | Error Budget |
| --- | --- | --- | --- |
| API availability | `>= 99.9%` | 28 days | 0.1% unavailability = 40.32 minutes |
| API latency | p95 `< 1500 ms` for `>= 99%` of 5m windows | 28 days | 1% slow-window budget |
| Report trigger success | `>= 99.5%` | 28 days | 0.5% failure budget = 201.6 minutes equivalent |
| Report job create success | `>= 99.5%` | 28 days | 0.5% failure budget = 201.6 minutes equivalent |

## 5. Error Budget Policy

Budget consumption controls:
1. At 25% consumption: investigate and open reliability ticket.
2. At 50% consumption: freeze non-critical changes until mitigation is tracked.
3. At 75% consumption: change freeze except break-fix and reliability work.
4. At 100% consumption: release stop; require engineering manager + SRE approval for any production change.

Reset behavior:
- Budget resets only when 28-day rolling window naturally moves forward.
- Do not manually reset budget after incident closure.

## 6. Alert Thresholds and Severity

### 6.1 API availability burn-rate alerts (`SLO 99.9%`)

Page (`SEV-2` default, escalate to `SEV-1` if customer-impacting):
```promql
(
  sum(rate(http_server_requests_seconds_count{status=~"5..",uri!~".*actuator.*"}[5m])) /
  sum(rate(http_server_requests_seconds_count{uri!~".*actuator.*"}[5m]))
) > (14.4 * 0.001)
and
(
  sum(rate(http_server_requests_seconds_count{status=~"5..",uri!~".*actuator.*"}[1h])) /
  sum(rate(http_server_requests_seconds_count{uri!~".*actuator.*"}[1h]))
) > (14.4 * 0.001)
```

Ticket (`SEV-3`):
```promql
(
  sum(rate(http_server_requests_seconds_count{status=~"5..",uri!~".*actuator.*"}[30m])) /
  sum(rate(http_server_requests_seconds_count{uri!~".*actuator.*"}[30m]))
) > (6 * 0.001)
and
(
  sum(rate(http_server_requests_seconds_count{status=~"5..",uri!~".*actuator.*"}[6h])) /
  sum(rate(http_server_requests_seconds_count{uri!~".*actuator.*"}[6h]))
) > (6 * 0.001)
```

### 6.2 API latency alerts

Page (`SEV-2`):
```promql
histogram_quantile(0.95, sum(rate(http_server_requests_seconds_bucket{uri!~".*actuator.*"}[15m])) by (le)) * 1000 > 2000
```

Ticket (`SEV-3`):
```promql
histogram_quantile(0.95, sum(rate(http_server_requests_seconds_bucket{uri!~".*actuator.*"}[30m])) by (le)) * 1000 > 1500
```

### 6.3 Report workflow alerts

Report trigger success ratio low (`SEV-2`):
```promql
sum(rate(reports_report_trigger_total{outcome!="success"}[15m])) /
sum(rate(reports_report_trigger_total[15m])) > 0.01
```

Report job create success ratio low (`SEV-2`):
```promql
sum(rate(reports_report_job_create_total{outcome!="success"}[15m])) /
sum(rate(reports_report_job_create_total[15m])) > 0.01
```

### 6.4 Dependency guardrail alerts

Readiness down for 2 minutes (`SEV-1`):
```promql
min_over_time(up{job="tou-report-backend"}[2m]) == 0
```

Redis unavailable for 3 minutes (`SEV-2`):
```promql
max_over_time(reports_redis_up[3m]) < 1
```

Dremio connection failures (`SEV-2`):
```promql
sum(increase(reports_db_connection_create_failed_total[10m])) > 3
```

## 7. Operating Procedure

1. On any page alert, follow `docs/runbooks/incident-response.md`.
2. During incident triage, record current error-budget consumption snapshot.
3. If burn-rate alert remains active for more than 30 minutes, apply deployment freeze.
4. At incident closure, attach SLI graph snapshots and budget-impact summary.

## 8. Governance and Review

Cadence:
- Weekly: review alert noise and threshold fit.
- Monthly: review SLO attainment and budget policy adherence.
- Quarterly: revise thresholds with SRE + engineering + product owners.

Required artifacts:
- SLO monthly review note,
- exceptions and approved overrides,
- action items for breached objectives.
