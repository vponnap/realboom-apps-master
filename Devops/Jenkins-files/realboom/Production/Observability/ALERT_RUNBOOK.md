# Alert runbook

One entry per alert. Each alert email links straight to its entry. All commands run on the EC2 instance (`ssh ubuntu@35.154.15.238`).
Dashboards are in Grafana under *Dashboards > Realboom* (SSH tunnel: `ssh -L 3010:localhost:3010 ubuntu@35.154.15.238`).

Quick tools: `docker ps -a --format '{{.Names}}\t{{.Status}}' | grep realboom` (what is up), `docker logs --tail 100 <container>`
(its log), Grafana *Application Logs* and *Log Failure Patterns* dashboards (all logs, 72 h).

## Services

### ServiceStoppedReporting
A Java service sent metrics 15 minutes ago and not in the last few minutes: it is down, restarting, or cannot reach the collector.
Check `docker ps -a | grep <service>` and `docker logs --tail 80 <container>`. If it is restart-looping, read the first error (usually a
config property, database or Kafka problem). Fix and redeploy its Jenkins job.

### HighHeapUsage
Heap above 90% of max for 10 minutes. Look at *JVM & Services > Heap used %* and GC time. A steady climb is a leak; a flat high line is
an undersized container. Short-term: restart the container. Long-term: raise the container memory limit (`MEM_LIMIT` in its
Jenkinsfile) and the JVM heap share in its Dockerfile, or find the leak.

### HighErrorRate
More than 5% of requests return 5xx. Open *HTTP & API > Endpoints returning 5xx* to find the endpoint, then the service log for the
exception. Common causes: a dependency down (database, another service), a bad deploy (compare with the blue deploy markers on the
dashboards), or a full disk.

### HighLatencyP95
p95 latency above 2 seconds for 10 minutes. Check *Service Drilldown*: busy CPU or GC points at the service; pending DB connections point at
the database; nothing busy means it is waiting on another service (see *API Gateway & Resilience*). Check the host is not starved
(*Host & Containers*).

### ConnectionPoolExhausted
Threads are waiting for a database connection. Look at the active vs max connections (*JVM & Services > HikariCP*) and slow queries /
locks (*PostgreSQL*). Fix the slow query or raise the pool size; do not just raise `max_connections` blindly.

### HighErrorLogRate
More than one ERROR line per second from a service. Open *Application Logs* filtered to that container and level ERROR, and read the most
frequent message.

## Data stores

### PostgresDown
The shared database is unreachable: nearly every service will fail. `docker ps -a | grep postgres`, `docker logs --tail 50 realboom-prod-postgres-container`.
If the disk is full, free space first, then `docker start realboom-prod-postgres-container`.

### PostgresConnectionsHigh
Connections above 80% of `max_connections`. See *PostgreSQL > Connections per database* to find which service holds them. Restart the
offender or reduce its pool size.

### PostgresCacheHitRatioLow
Under 90% of reads come from memory. The server is short of memory for the data size, or a query is scanning big tables. Check temp
files and slow queries; add an index or memory.

### KafkaBrokerDown
No broker reachable: Dispatch, Ride, NMS, Payment and Wallet events stop. `docker ps -a | grep kafka`, `docker logs --tail 50 realboom-prod-kafka`.
Check disk space and memory (the broker has a 1 GB limit).

### KafkaConsumerLagHigh
A consumer group is more than 1000 messages behind for 10 minutes. See *Kafka > Lag by consumer group and topic*. The consumer service is
stuck, down or too slow: check its log, restart it.

### RedisDown
A Redis instance is down. `docker ps -a | grep redis`. For `realboom-prod-search-redis-container`, search indexing stops until it is back.

### RedisMemoryHigh
Redis uses more than 90% of its memory limit. See *Redis > Memory used* and keys. Look for a stream or key growing without limit.

### ElasticsearchClusterRed
The search index is unavailable. `curl -s localhost:9201/_cluster/health?pretty` and `docker logs --tail 50 realboom-prod-elasticsearch`.
Usually disk space or memory. Search is degraded until fixed; indexing events queue in Redis meanwhile.

## Infrastructure

### HostDiskSpaceCritical
The root disk has under 12% free. Builds, image pulls and container logs fail. Act now:
`docker image prune -a -f`, empty large container logs
(`sudo sh -c 'for f in $(ls -S /var/lib/docker/containers/*/*-json.log | head -8); do : > "$f"; done'`),
`sudo journalctl --vacuum-size=200M`, stop unused stacks. Then grow the EBS volume (EC2 > Volumes > Modify).

### HostDiskSpaceLow
Under 25% free for 15 minutes. Same steps as above, less urgently. See *Capacity & Forecast* for what is growing.

### HostDiskFullWithin24h
At the current pace the disk fills within a day. *Capacity & Forecast > Container disk growth* shows who is writing. Typical culprits:
a service logging in a loop, old images, Prometheus or Loki storage (check their limits).

### HostMemoryHigh
Host memory above 90%. See which containers are near their limits (*Host & Containers > Memory used vs limit*). Stop unneeded stacks or
resize the instance.

### HostCpuHigh
CPU above 85% for 15 minutes. After a reboot or a big deploy this is normal for a few minutes. Otherwise find the container
(*Host & Containers > CPU by container*). Remember the instance is burstable: sustained load drains CPU credits (CloudWatch).

### ContainerRestartingFrequently
A container restarted more than 3 times in 15 minutes (crash loop or OOM kills). `docker inspect <container> --format '{{.State.OOMKilled}}'`
tells whether it ran out of memory. Read `docker logs` for the startup error.

### ContainerMemoryNearLimit
A container uses more than 92% of its memory limit and risks an OOM kill. Raise its `MEM_LIMIT` or reduce its heap/pool sizes.

### MetricsTargetDown
Prometheus cannot scrape one of its targets (`job` in the alert). The exporter container is down or renamed: check `docker ps` for it and
the *Observability Stack Health* dashboard.

## Observability stack and edge

### LogPipelineDown
Loki or Alloy is down, so new logs are not stored. `docker ps -a | grep -E "loki|alloy"`, check their logs, restart them (or rerun the
Observability job).

### OtelCollectorRefusingData
The collector is shedding metric points (memory limiter). Check its memory on *Observability Stack Health*; raise its limit in the
Observability Jenkinsfile if the platform has grown.

### SiteDown
The external probe cannot reach the site (the instance in `instance`: `https://pasupukumkuma.net` is the customer site, `https://ops.pasupukumkuma.net` the staff portal, and the gateway health URL is the internal check). Check nginx (`sudo systemctl status nginx`, `sudo nginx -t`,
`/var/log/nginx/error.log`), then the gateway (`docker logs realboom-prod-gateway-container`), then DNS and the security group.

### TlsCertificateExpiresSoon
The HTTPS certificate expires in under 14 days, so automatic renewal is failing. `sudo certbot renew --dry-run` shows why (usually port 80
blocked or DNS changed). Renew with `sudo certbot renew` and `sudo systemctl reload nginx`.

## Capacity and authentication

Dashboard: *Capacity & Auth (per service)*. Pick the service and its container at the top.

### ServiceCpuSaturated
The JVM used over 80% of the CPUs it may use for 10 minutes. Check *Capacity & Auth > CPU cores used vs limit* and requests per second: if
both rose together it is real load. Short-term: raise `CPU_LIMIT` in the service's Jenkinsfile and redeploy. Long-term: run a second
instance behind the gateway, or find the endpoint that got more expensive (*HTTP & API > Slowest endpoints*). For UAM, password hashing is
CPU bound, so a login burst saturates it first (see *UamLoginFailureRatioHigh*).

### ContainerCpuThrottled
Needs cAdvisor. The container is paused in over 25% of scheduling periods because it hits its `--cpus` limit, so latency rises even if the
average CPU looks fine. Raise `CPU_LIMIT` or reduce the work per request. Also see *ServiceCpuSaturated*.

### GcPauseRatioHigh
The service spends over 10% of its time stopped for garbage collection. Open *Capacity & Auth > Live set after GC*. If the live set is close
to the maximum, the heap is too small: raise `MEM_LIMIT` and the heap share in the Dockerfile. If the live set is small but allocation is
high, look for a code path creating large temporary data. Compare SerialGC with G1 in a load test before changing the collector.

### HikariAcquireSlow
Requests wait over 50 ms on average for a database connection. Check *Capacity & Auth > Connection usage time*: long usage means slow
queries or locks (*PostgreSQL*), short usage with all connections busy means the pool is too small. Raise `UAM_POSTGRES_MAX_POOL_SIZE`
(or the service's equivalent) only while instances x pool stays below Postgres `max_connections` minus headroom.

### JvmLiveSetGrowing
The data still alive after garbage collection grew 25% in 3 hours and is over half of the old generation: a probable memory leak (or a
cache without a bound). Take a class histogram inside the container (`docker exec <container> jcmd 1 GC.class_histogram | head -30`), then
restart it as a stop-gap. Heap dumps are deliberately not exposed over HTTP.

### UamLoginFailureRatioHigh
Over half of the credential checks fail for 10 minutes (at least 0.2 attempts/s). Open *Capacity & Auth > UAM authentication*. A spike
together with *UamLockoutSpike* is credential stuffing: look at the audit screen for the source and block it at nginx or the gateway.
Failures with no lockouts may be a client with a stale password, or a fault rejecting valid users (database, hashing queue).

### UamLockoutSpike
More than 20 accounts were locked out in 5 minutes. Likely an attack against many accounts or a client retrying a wrong password. Check the
audit screen for the addresses involved. Admins can unlock an account from Access management; do not unlock in bulk during an attack.

### UamAuditPersistErrors
Authentication audit events could not be stored, so the audit trail has gaps. Check UAM's database (disk, locks, connection pool) and its log
(`docker logs --tail 100 realboom-prod-uam-container | grep "Unable to persist"`). Logins keep working; fix the database, there is no replay.

### UamJwtValidationFailureSpike
UAM rejects over 5 access tokens per second. The `reason` label on *UAM authentication > JWT validation failures* tells why: `expired` in
bulk means clients are not refreshing; `invalid_signature` or `other` right after a deploy means the JWT secret differs between instances.

## Log-based alerts

### LogDiskFull
A container logged "No space left on device". Treat as *HostDiskSpaceCritical*, then restart the container that reported it.

### LogOutOfMemory
A JVM threw `OutOfMemoryError`. See *HighHeapUsage*; the container is usually restarted by Docker (`ExitOnOutOfMemoryError`).

### LogStartupFailure
A service logged "APPLICATION FAILED TO START". Open *Log Failure Patterns*, pick the signature, and read the message (missing property,
database, Kafka, bean error). Fix the cause and redeploy.
