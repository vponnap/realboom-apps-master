# Realboom observability

One pipeline (`Observability/Jenkinsfile`) deploys the whole metrics stack. Everything it needs is in this folder and is baked into
the images, so there is nothing to prepare on the server.

```
Java services --OTLP--> otel-collector :4318 --> :8889 --+
node_exporter (host :9400) -----------------------------+--> Prometheus (:9190) --> Grafana (:3010)
cAdvisor, postgres / redis / kafka / elasticsearch exporters -+     + alert rules
```

| Container | Purpose | Memory limit |
|---|---|---|
| `realboom-prod-otel-collector` | receives the services' OTLP metrics, re-exposes them for Prometheus | 256 MB |
| `realboom-prod-prometheus` | stores metrics (15 days or 2 GB, whichever comes first), evaluates alerts | 768 MB |
| `realboom-prod-grafana` | dashboards | 384 MB |
| `realboom-prod-loki` | stores the container logs (72 hours) | 512 MB |
| `realboom-prod-alloy` | reads every `realboom-*` container's log through the Docker API and ships it to Loki | 256 MB |
| `realboom-prod-node-exporter` | host CPU, memory, disk, network | 64 MB |
| `realboom-prod-cadvisor` | per-container CPU, memory, restarts, network | 256 MB |
| `realboom-prod-postgres-exporter` / `redis-exporter` / `kafka-exporter` / `elasticsearch-exporter` | data store metrics | 64 / 64 / 128 / 64 MB |

## Dashboards (folder "Realboom" in Grafana)

| Dashboard | What it shows |
|---|---|
| Platform Overview (home) | services and containers up, restarts, requests and 5xx rate, host CPU / memory / **disk**, data store status, per-service table, firing alerts |
| JVM & Services | heap, non-heap, GC, threads, CPU, load, uptime, HikariCP pools, error / warning logs, per service |
| HTTP & API | traffic, status classes, 5xx and 4xx rate, latency p50 / p95 / p99 and average, busiest / slowest endpoints, endpoints returning 5xx |
| PostgreSQL | up, uptime, connections vs max, cache hit ratio, transactions, rows read / written, database sizes, temp files, locks, deadlocks |
| Kafka | brokers, topics, partitions, consumer lag per group / topic, messages in / out |
| Redis | up, clients, memory, hit ratio, commands/s, keys, evictions, network (per instance) |
| Elasticsearch | cluster status, nodes, documents, index size, shards, heap, search and indexing rate |
| Application Logs | log volume and errors per container, error counts, a searchable log stream (filter by container, level, text) and an errors-and-exceptions-only stream |
| API Gateway & Resilience | traffic, errors and latency per route, circuit breakers, retries |
| Security & Auth | 401 / 403 / 429 rates, login attempts and failure share, endpoints returning 401/403, failed-login log lines |
| Capacity & Forecast | hours until the disk is full, 24 h disk forecast, container writable-layer size and growth, memory and heap headroom, log ingestion per day |
| Log Failure Patterns | how often each known failure (out of disk, OOM, startup, connections, DB pool, migrations, Kafka, Eureka, JWT, config) appears in the logs |
| Observability Stack Health | scrape targets, Prometheus, collector, Alloy and Loki health |
| Service Drilldown | one service end to end: golden signals, JVM and its logs |
| External Availability & TLS | external probes of the site, response time, HTTPS certificate days left |
| Edge Traffic (nginx) | requests, status codes, 5xx, response time and busiest endpoints / clients per hostname, from nginx's access log |
| Capacity & Auth (per service) | CPU cores used vs the container limit and the 65% scaling target, CPU-seconds per request, memory (live set after GC, container working set vs limit, CPU throttling), database pool pressure, and the UAM login / refresh / OTP / lockout / JWT metrics; choose the service and its container |
| Host & Containers | host CPU by mode, memory, disk used and free, disk I/O, network, load; per container CPU, memory vs limit, network, restarts, uptime |

### Logs

Alloy collects the logs of every container named `realboom-*`. For the Java services it joins stack traces into one entry, extracts the log level (`level` label) and **drops DEBUG/TRACE lines**; Loki deletes everything older than **72 hours** (`loki/config.yaml`, `retention_period`). In Grafana open *Dashboards > Realboom > Application Logs*, or *Explore > Loki* with `{container="realboom-prod-uam-container"} |= "ERROR"`.

## Alerts (`prometheus/alerts.yml` and `alerts-extra.yml`, 35 rules)

Services: stopped reporting, heap above 90%, 5xx above 5%, p95 above 2 s, connection pool exhausted, error log flood.
Data stores: PostgreSQL down / connections above 80% / cache ratio low, Kafka broker down / consumer lag, Redis down / memory,
Elasticsearch red. Infrastructure: disk below 12% (critical) or 25% (warning), memory above 90%, CPU above 85%, container
restart loop, container near its memory limit, a scrape target down.
Capacity: service CPU above 80%, container CPU throttled, GC pause time above 10%, slow database connection acquisition, live heap data
growing (leak). UAM authentication: login failure ratio, lockout spike, audit persist errors, JWT validation failure spike.

Alerts show on the Prometheus **Alerts** page and in the *Firing alerts* tile of the Platform Overview. No Alertmanager is
deployed, so nothing is sent by email or chat yet.

## Beyond the dashboards

* **Validation:** `scripts/validate_dashboards.py` runs every panel query against Grafana's data sources and reports OK / EMPTY / ERROR, with
  suggestions when a metric has a different name. The pipeline runs it as its last stage (informational); run it by hand with
  `GRAFANA_URL=http://localhost:3010 GRAFANA_USER=admin GRAFANA_PASSWORD=... python3 scripts/validate_dashboards.py`.
* **Deploy markers:** every dashboard draws a blue line whenever a realboom container restarts (derived from cAdvisor), so a change in latency or
  errors can be matched to a deploy.
* **Logs to traces:** the Loki data source turns the `[traceId-spanId]` in a Java log line into a link to the trace in **Jaeger** (also a data source).
* **Edge logs:** nginx writes a JSON access log (`log_format realboom_json` in `nginx-realboom.conf`); Alloy mounts `/var/log/nginx` and ships it.
  After updating the nginx site file run `sudo nginx -t && sudo systemctl reload nginx` for it to start.
* **Runbook:** every alert email links to its entry in `ALERT_RUNBOOK.md` (what it means, what to check, how to fix).

## Email alerts

Grafana evaluates **38 alert rules** (the 35 Prometheus rules plus 3 log rules: disk full, out of memory, startup failure) and emails
them through the **realboom-email** contact point. Email goes through the Gmail account stored in the Jenkins credential
`smtp-credentials` (the account documented in `secrete.txt`; the password is never written to this repository).

* Recipients: the `ALERT_EMAIL_TO` setting of the pipeline (comma or semicolon separated). Default: the SMTP account itself.
* Routing: one email per alert and service (`grafana/alerting/policies.yaml`); critical alerts repeat every hour, others every 4 hours.
* Test it: Grafana > Alerting > Contact points > `realboom-email` > Test.
* Rules are generated from `prometheus/alerts*.yml`: edit those, then `cd grafana && python3 generate_grafana_alerts.py alerting/rules.yaml`.
* The Prometheus copies of the rules still feed the *Firing alerts* tile; only Grafana sends email.

## Access

Ports 3010 (Grafana) and 9190 (Prometheus) should stay closed in the AWS security group. Use a tunnel:

```
ssh -L 3010:localhost:3010 -L 9190:localhost:9190 ubuntu@35.154.15.238
```

then open `http://localhost:3010` (login: the `realboom_grafana_creds` credential).

## Changing things

* Dashboards: the JSON in `grafana/dashboards/` is generated by `grafana/generate_dashboards.py` (`python3 generate_dashboards.py dashboards`); edit the script or the JSON, then rerun the pipeline.
* Alert thresholds: edit `prometheus/alerts.yml`, rerun the pipeline.
* New scrape target: add a job to `prometheus/prometheus.yml`.
* Latency percentiles need the `http.server.requests` histogram, which the Java service pipelines enable through
  `SPRING_APPLICATION_JSON`; a service shows percentiles only after it is redeployed with that setting.
