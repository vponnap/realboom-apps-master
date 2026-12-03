# Observability Dashboard Mapping

This document maps actuator + Micrometer metrics to practical Grafana panels.

## Endpoints

- Health liveness: `/actuator/health/liveness`
- Health readiness: `/actuator/health/readiness`
- Prometheus scrape: `/actuator/prometheus`

## Naming note

Micrometer metric names use dot notation in code, and are exported to Prometheus with underscores.
Example:
- Code: `reports.redis.up`
- Prometheus: `reports_redis_up`

## Core Panels

1. API Throughput (RPS)
- Query:
```promql
sum(rate(http_server_requests_seconds_count{uri!~".*actuator.*"}[1m]))
```

2. API Error Rate (%)
- Query:
```promql
100 * sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m])) / sum(rate(http_server_requests_seconds_count[5m]))
```

3. p95 API Latency (ms)
- Query:
```promql
histogram_quantile(0.95, sum(rate(http_server_requests_seconds_bucket[5m])) by (le)) * 1000
```

4. Report Config Create Volume
- Query:
```promql
sum(rate(reports_report_config_create_total[5m])) by (outcome, autosave)
```

5. Report Trigger Volume
- Query:
```promql
sum(rate(reports_report_trigger_total[5m])) by (outcome)
```

6. Report Job Create Volume
- Query:
```promql
sum(rate(reports_report_job_create_total[5m])) by (outcome)
```

7. Report Trigger Duration p95 (ms)
- Query:
```promql
histogram_quantile(0.95, sum(rate(reports_report_trigger_duration_seconds_bucket[5m])) by (le)) * 1000
```

8. Report Job Create Duration p95 (ms)
- Query:
```promql
histogram_quantile(0.95, sum(rate(reports_report_job_create_duration_seconds_bucket[5m])) by (le)) * 1000
```

9. JVM Heap Usage (%)
- Query:
```promql
reports_jvm_heap_usage_ratio * 100
```

10. Live Threads
- Query:
```promql
reports_jvm_threads_live
```

11. Redis Availability
- Query:
```promql
reports_redis_up
```

12. Redis Ping (ms)
- Query:
```promql
reports_redis_ping_ms
```

13. DB Active Connections (Dremio Flight)
- Query:
```promql
reports_db_pool_active
```

14. DB Peak Active Connections
- Query:
```promql
reports_db_pool_peak
```

15. DB Connection Create Rate
- Query:
```promql
sum(rate(reports_db_connection_created_total[5m]))
```

16. DB Connection Create Failures
- Query:
```promql
sum(rate(reports_db_connection_create_failed_total[5m]))
```

## SLO-Aligned Alert Thresholds

Formal resilience standards live in:
- `docs/runbooks/operational-resilience.md`

Use the following as dashboard-to-alert mapping anchors:

1. API availability fast burn-rate page:
- Trigger when 5m and 1h error ratios both exceed `14.4 * 0.001` (99.9% SLO burn policy).

2. API availability slow burn ticket:
- Trigger when 30m and 6h error ratios both exceed `6 * 0.001`.

3. API latency page:
- Trigger when p95 latency exceeds `2000 ms` on 15m window.

4. API latency ticket:
- Trigger when p95 latency exceeds `1500 ms` on 30m window.

5. Report trigger success degradation:
- Trigger when non-success ratio exceeds `1%` for 15m.

6. Report job create success degradation:
- Trigger when non-success ratio exceeds `1%` for 15m.

7. Readiness health down:
- Trigger when readiness is down for 2m.

8. Redis unavailable:
- Trigger when `reports_redis_up < 1` for 3m.

9. Dremio connection failures:
- Trigger when connection create failures exceed `3` in 10m.
