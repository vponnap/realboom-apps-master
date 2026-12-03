# Realboom deployment runbook

Deploy order and prerequisites for the realboom Jenkins pipelines in this folder. Host ports are listed in [deployment.md](deployment.md).

## 1. Prerequisites

### Jenkins host

| Item | Detail |
|---|---|
| Tools | Gradle `gradle-9` and JDK `jdk21`, configured in Jenkins Global Tool Configuration (used by every backend pipeline) |
| Docker | Installed, and the `jenkins` user can run `docker` |
| Agent | All pipelines use `agent any`. Docker and the host paths below must be on the same node |
| Disk | `/var/lib/jenkins/artifacts/rou-shared-lib` must be writable by `jenkins` (AngularCommon writes the shared library there) |

### Host paths and files

| Path | Used by | Purpose |
|---|---|---|
| `/opt/realboom/data/dms-documents` | DMS (Develop) | Bind mount for uploaded documents. Create it before the first DMS deploy. Production stores documents in S3 instead (see below) |
| `/opt/rider/secrets/firebase-service-account.json` | UAM, NMS, MatrimonyAPIService | Firebase (FCM) service account key. The path is inherited from the original pipelines |

### Production document storage (DMS on S3)

The `prod` profile of DMS refuses to start with local, unencrypted storage (`railcab.dms.storage.require-encryption=true`; error: `provider 'local' with encryption mode NONE does not encrypt documents at rest`). The Production DMS job therefore stores documents in S3 with server-side encryption. Develop keeps local storage (`/opt/realboom/data/dms-documents`), because the `dev` profile does not require encryption.

Set it up once, before the first Production DMS deploy:

1. **Bucket.** Create an S3 bucket in `ap-south-1` named like `DMS_AWS_BUCKET` in `Production/DMS/Jenkinsfile` (default `realboom-prod-dms-documents`; bucket names are global, so change both if it is taken). Keep **Block all public access** on. Default encryption: SSE-S3 (AES-256).
2. **Instance role.** Attach an IAM role to the Production EC2 instance. The job passes no access keys; the AWS SDK uses the instance role. Policy (replace the bucket name if changed):
   ```json
   {
     "Version": "2012-10-17",
     "Statement": [
       { "Effect": "Allow", "Action": ["s3:ListBucket"], "Resource": "arn:aws:s3:::realboom-prod-dms-documents" },
       { "Effect": "Allow", "Action": ["s3:GetObject", "s3:PutObject", "s3:DeleteObject"], "Resource": "arn:aws:s3:::realboom-prod-dms-documents/*" }
     ]
   }
   ```
   **Browser access (staff portal).** The portal opens a document through a short-lived signed link straight to the bucket, so two things are needed besides the IAM role: the portal's Content Security Policy lists the bucket host in `connect-src` and `img-src` (`Rider_Web/security-headers.conf`, rebuild the Web job after a change), and the bucket has a CORS rule for the portal's address (S3 → bucket → Permissions → Cross-origin resource sharing):
   ```json
   [
     {
       "AllowedOrigins": ["https://ops.pasupukumkuma.net"],
       "AllowedMethods": ["GET", "HEAD"],
       "AllowedHeaders": ["*"],
       "ExposeHeaders": ["ETag", "Content-Length", "Content-Type"],
       "MaxAgeSeconds": 3000
     }
   ]
   ```
   Add the dev address `https://ops-dev.pasupukumkuma.net` to `AllowedOrigins` if that site reads the same bucket.
3. **Job settings** (already in `Production/DMS/Jenkinsfile`): `DMS_STORAGE_PROVIDER=s3`, `DMS_STORAGE_ENCRYPTION_MODE=SSE_S3`, `DMS_AWS_REGION`, `DMS_AWS_BUCKET`. Use `SSE_KMS` plus `DMS_STORAGE_KMS_KEY_ID` instead if a customer-managed key is required (the role then also needs `kms:GenerateDataKey` and `kms:Decrypt` on that key).
4. **Existing documents.** Files already on the old local disk are not moved. Copy them across with `aws s3 sync /opt/realboom/data/dms-documents s3://<bucket>/` (check the key layout against a document uploaded after the switch before syncing).
5. **Verify.** `docker logs realboom-prod-dms-container` shows the application started with no `StorageEncryptionGuard` error; upload a document in the app and confirm the object appears in the bucket with encryption `AES256`.

If the container fails with `AccessDenied` or `Unable to load credentials`, the instance role is missing or lacks the policy above. The Admin service calls DMS too, so a DMS outage also affects driver and vendor document screens there.

### Jenkins credentials

| ID | Type | Used by |
|---|---|---|
| `github-token` | SSH private key | Every pipeline (git checkout) |
| `realboom_eureka_creds` | Username with password | ServiceRegistry, plus every service that registers with Eureka |
| `realboom_internal_service_token` | Secret text | ConfigService and all services that read Config. Must be **the same value** everywhere |
| `realboom_postgres_creds` | Username with password | Admin, DMS, NMS, UAM, MatrimonyAPIService (Postgres user and password) |
| `realboom_admin_jwt_secret` | Secret text | See the pipeline that references it |
| `smtp-credentials` | Username with password | NMS, Observability (Grafana alert emails) |
| `razorpay-key-id`, `razorpay-key-secret`, `razorpay-webhook-secret` | Secret text | PaymentService  |
| `realboom_grafana_creds` | Username with password | Observability (Grafana admin login) |

### Source repositories

- `https://github.com/Rajasekhara018/realboom-rider-app.git` must exist (branch `dev`). Every backend, Angular and Flutter pipeline checks out from it. The folder names inside it (`Rider_*`, `Rider-angular-common`) are unchanged from the originals.
- Matrimony pipelines still use `https://github.com/Rajasekhara018/customer-app.git` (branch `dev`).

### Other

- **Network:** `realboom-network` is created by the pipelines if it is missing. MatrimonyAPIService uses it too (no separate matrimony network any more).
- **Ports:** make sure the ports in [deployment.md](deployment.md) are free on the host and open in the security group where needed.

## 2. Shared infrastructure

No separate infra pipeline exists. Each service's "Ensure ..." stage creates the shared container if it is not running and skips it otherwise, so the first service that needs it creates it.

| Container | Created by (first deploy) |
|---|---|
| `realboom-jaeger-container` | ServiceRegistry |
| `realboom-postgres-container` | The first service that needs Postgres (UAM in this order) |
| `realboom-redis` | ConfigService |
| `realboom-kafka` | DispatchService, RideService |
| `realboom-elasticsearch`, `realboom-search-redis-container` | SearchAPI |

The shared infra containers use host ports shifted to avoid bestride on the same host: Postgres 5433, Redis 6579, Search Redis 6381, Kafka 9093, Elasticsearch 9201, Jaeger 16687. Containers still talk to each other on the standard internal ports over `realboom-network`.

## 3. Deployment order

Run each pipeline in Jenkins and confirm it is healthy before moving to the next group.

### Phase 1: platform

1. **ServiceRegistry** (9100). Everything else registers with Eureka, so it goes first. Open `http://<host>:9100` and log in with `realboom_eureka_creds`.
2. **ConfigService** (9102). Starts Redis and Postgres. Others read live settings from it when `CONFIG_LIVE_ENABLED` is `true` (the default is `false`).
3. **AuditService** (9106). ApiGateway, NMS and PaymentService call it.

### Phase 2: identity and core data

4. **UAM** (9103).
5. **DMS** (9104).
6. **NMS** (9111). Needs the Firebase key and SMTP credentials.
7. **CustomerService** (9107).
8. **OnboardingService** (9112).
9. **WorkflowService** (9119).

### Phase 3: business services

10. **PricingService** (9114).
11. **LocationService** (9110).
12. **DispatchService** (9108). Starts Kafka.
13. **RideService** (9115). Uses Kafka, and calls Dispatch, Location and Pricing.
14. **PaymentService** (9113).
15. **DriverEarningsService** (9109).
16. **TrainService** (9118).
17. **SearchAPI** (9116, management 9117).
18. **WalletService** (9121). Shared credits ledger (customer wallet, agent float). Creates its own database `realboom_wallet` in the shared Postgres, starts Kafka if needed, and registers as `RIDER-WALLETSERVICE`. Needs UAM (token secret and lookups) and the internal service token.
18a. **FranchiseService** (9124). Franchises, plans, per-application terms and agents (moved out of UAM; see `docs/FRANCHISE_SERVICE_EXTRACTION.md`). Creates its own database `realboom_franchise` in the shared Postgres and registers as `REALBOOM-FRANCHISESERVICE`. Needs UAM (token secret and logins, roles, grants), NMS (welcome mails) and the internal service token; deploy it after UAM and NMS and before the ApiGateway and the MatrimonyAPIService, which look franchise codes up in it.
19. **Admin** (9105). It calls most of the services above, so deploy it after them.

### Phase 4: entry point

20. **ApiGateway** (9101). It routes to all services through Eureka, so deploy it once they are registered. Browsers reach the backend through port 9101.

### Phase 5: frontends

21. **AngularCommon**. Builds the shared library (`rou-shared-lib`) and stores the `.tgz` in `/var/lib/jenkins/artifacts/rou-shared-lib`. Web, AdminWeb and WalletWeb fail without it.
22. **Web** (8101), **AdminWeb** (8102), **CustomerApp** (8103), **DriverApp** (8104), **WalletWeb** (8105). These are not 101 to 104 because Chrome blocks those ports (ERR_UNSAFE_PORT).
23. **ReportService** (9122). The Report Hub backend (report generation, schedules, files). Its data lives in PostgreSQL (database `realboom_reports`, created in the shared Postgres; Flyway builds the schema) and it has no Elasticsearch of its own: what it saves is published to the SearchAPI through that service's Redis stream (`realboom-<env>-search-redis-container`, also used for the service's cache and locks), and the report screens read through the SearchAPI (`/api/v1/search/elastic/{model}/getall`, models `report`, `report-configuration`, `report-system-config`, `report-custom-field`, `report-template`, `report-audit-log`, `report-merchant`). Deploy **SearchAPI first**: the ReportService job stops with a clear message when its Redis is missing. Needs the `reports_*` credentials and the gateway forward key. Deploy it before ReportsWeb. The gateway must route `/api/v1/reports/**` to it (route and privileges: see the ReportService notes in `Rider_ReportService/docs/`).
24. **ReportsWeb** (8106). The reports screens, loaded into the staff portal as the federation remote `railcab-reports`: the ops nginx site needs `location /reports-remote/ { proxy_pass http://127.0.0.1:8106/; ... }` (in `nginx-ops-pasupukumkuma.conf`). Rebuild **Web** afterwards.

### Phase 6: matrimony

23. **MatrimonyAPIService** (9120). Runs on PostgreSQL (database `matrimonial` in the shared Postgres container, created by the pipeline) and needs the Firebase key file on the host (`/opt/rider/secrets/firebase-service-account.json`, the same file UAM and NMS use). It sends no mail, takes no payments and stores no files itself: it calls NMS, PaymentService and DMS over the Docker network.
24. **MatrimonyWeb** (105), **MatrimonyCustomer** (106).

### Phase 7: observability (optional, any time)

25. **Observability** (Prometheus 9190, Grafana 3010). Deploys the OpenTelemetry Collector, Prometheus (15 days / 2 GB), Grafana with 8 provisioned dashboards, 21 alert rules, the exporters for the host, containers, PostgreSQL, Redis, Kafka and Elasticsearch, and Loki + Alloy so Grafana can search the container logs (3 days kept). Needs `realboom_grafana_creds`, `realboom_postgres_creds` and `smtp-credentials` (alert emails). Deploy it any time; the Java services retry their push every minute. See [Observability/README.md](Observability/README.md). Keep ports 3010 and 9190 closed in the security group and use an SSH tunnel.

## 4. Verification

- Eureka (`http://<host>:9100`) lists all the backend services as UP.
- `docker ps --filter name=realboom` shows every container running and not restarting.
- Frontend origins appear in the CORS lists (ApiGateway, AuditService, ConfigService, TrainService, MatrimonyAPIService). Web is 8101, AdminWeb 8102, MatrimonyWeb 105, MatrimonyCustomer 106.

## 5. Notes and known gaps

- Every service pipeline rebuilds and replaces its own container (`docker rm -f`), so you can redeploy one service at a time.
- If the order is wrong, services usually retry registration with Eureka and recover. Phase 5 and the Matrimony prerequisites are the hard dependencies.
- The frontends are built in their source repos. Any gateway URL baked in there must point to `:9101`.
- `TRAIN_PUBLIC_BASE_URL` in TrainService is `http://35.154.15.238:9101`. Change it if the host differs.
- The JWT secret and some other values are still plain text in the Jenkinsfiles, copied from the originals. Move them to Jenkins credentials before production.

## 5. Domain mapping (realboom.thebridaldesire.com)

Host nginx on the EC2 instance fronts the apps by hostname. The config is [nginx-realboom.conf](nginx-realboom.conf).

| Hostname | Goes to |
|---|---|
| `realboom.thebridaldesire.com` | Web (8101); `/api/` goes to ApiGateway (9101), including the in-app WebSocket |
| `admin.realboom.thebridaldesire.com` | AdminWeb (8102) |
| `customer.realboom.thebridaldesire.com` | CustomerApp (8103) |
| `driver.realboom.thebridaldesire.com` | DriverApp (8104) |
| `matrimony.realboom.thebridaldesire.com` | MatrimonyCustomer (106) |
| `matrimony-ops.realboom.thebridaldesire.com` | MatrimonyWeb, the ops portal (105) |
| `wallet.realboom.thebridaldesire.com` | WalletWeb (8105); its API calls go to the gateway at `/api/v1/wallet` |

The matrimony API has no hostname of its own: the apps call `https://realboom.thebridaldesire.com/api/v1/matrimony` and the ApiGateway proxies it to `realboom-matrimony-api-container:9004` (env `MATRIMONY_API_URL`).

Steps, in order:
1. **DNS:** add A records for the six hostnames above (or one wildcard `*.realboom`) pointing at the instance's public IP (`35.154.15.238`).
2. **Security group:** open inbound 80 and 443. The app ports (8101 and so on) no longer need to be public once nginx fronts them.
3. **Install the site on the server:**
   `sudo cp nginx-realboom.conf /etc/nginx/sites-available/realboom`, then
   `sudo ln -sf /etc/nginx/sites-available/realboom /etc/nginx/sites-enabled/realboom`, then
   `sudo nginx -t && sudo systemctl reload nginx`.
4. **HTTPS:** once DNS resolves, `sudo certbot --nginx -d realboom.thebridaldesire.com -d admin.realboom.thebridaldesire.com -d customer.realboom.thebridaldesire.com -d driver.realboom.thebridaldesire.com -d matrimony.realboom.thebridaldesire.com -d matrimony-ops.realboom.thebridaldesire.com -d wallet.realboom.thebridaldesire.com`.
5. **Redeploy** the apps and services that carry the new origin or API URL: ApiGateway, AuditService, ConfigService, TrainService, MatrimonyAPIService (CORS and the matrimony route); Web, AdminWeb, MatrimonyWeb (Angular builds with the realboom API URL); CustomerApp and DriverApp (their `GATEWAY_ORIGIN` now defaults to `https://realboom.thebridaldesire.com`).

If another site file already defines `$connection_upgrade`, delete the `map` block at the top of `nginx-realboom.conf`, otherwise nginx reports a duplicate.
