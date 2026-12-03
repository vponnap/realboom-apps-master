# QA Automation: local end-to-end run

How the QA Automation feature (dashboard, studio, endpoint inventory, API documents, evidence, login rate limit) was run end to end on one Windows machine, and how to repeat it.
Local data only: nothing here touches QA, UAT or production. All passwords below are throwaway values for a laptop database.

Scripts: `realboom-qa/e2e-local/` (run them from that folder; they write to `run/` and `shots/`, both git-ignored).

## 1. What you need
| Need | Version / note |
|---|---|
| Docker Desktop (engine running) | for Postgres and Redis (`docker-compose.integration.yml`) |
| Java 21, Node 22 (the scripts use the global `WebSocket` and `fetch`), Chrome | Selenium Manager fetches the driver; internet needed once |
| 16 GB RAM | UAM, gateway, ConfigService, DMS (about 2 GB together) + Angular dev server + Chrome |

## 2. Ports
| Port | What |
|---|---|
| 5432 / 6379 | Postgres (`rider`/`rider`) and Redis from the compose file |
| 9103 | Rider_UAM |
| 9101 | Rider_ApiGateway |
| 9102 | Rider_ConfigService |
| 9104 | Rider_DMS (optional: PDF and screenshot upload/open) |
| 8999 | `e2e-local/gateway-forwarder.mjs` (Rider_Web's development environment expects the gateway on 8999) |
| 4200 | Rider_Web (`npm start`), or `e2e-local/portal-sim.mjs` for a production-like portal |

## 3. Start the stack (in this order)
```bash
# 0. infrastructure; create the databases the compose init script does not create
docker compose -f docker-compose.integration.yml up -d postgres redis
docker exec bestride-postgres psql -U rider -d rider -c "CREATE DATABASE railcab_config OWNER rider"
docker exec bestride-postgres psql -U rider -d rider -c "CREATE DATABASE railcab_uam_e2e OWNER rider"   # a fresh UAM database: an old one has users whose passwords you do not know

# 1. build the jars, one Gradle build at a time
(cd Rider_UAM && ./gradlew bootJar -x test); (cd Rider_ApiGateway && ./gradlew bootJar -x test)
(cd Rider_ConfigService && ./gradlew bootJar -x test); (cd Rider_DMS && ./gradlew bootJar -x test)
```
Common throwaway values: `JWT_SECRET=local-e2e-jwt-secret-0123456789-0123456789-abcdef`, `GATEWAY_FORWARD_KEY=local-e2e-gateway-forward-key`, `RIDER_INTERNAL_SERVICE_TOKEN=local-rider-service-token`.

```bash
# 2. UAM (Postgres mode). First start takes about 70 s, then it seeds roles, permissions and the admin for another ~20 s:
#    log in only after `select count(*) from uam_users` is 1, or the first login says "Invalid username or password".
cd Rider_UAM && SPRING_PROFILES_ACTIVE=dev,postgres UAM_POSTGRES_URL=jdbc:postgresql://localhost:5432/railcab_uam_e2e \
  UAM_POSTGRES_USERNAME=rider UAM_POSTGRES_PASSWORD=rider JWT_SECRET=... GATEWAY_FORWARD_KEY=... RIDER_INTERNAL_SERVICE_TOKEN=... \
  NMS_INTERNAL_API_KEY=local-nms-key SERVICE_DISCOVERY_ENABLED=false EUREKA_USERNAME=x EUREKA_PASSWORD=x \
  UAM_BOOTSTRAP_ADMIN_USERNAME=admin@realboom.com UAM_BOOTSTRAP_ADMIN_PASSWORD='Local#Admin1234' UAM_BOOTSTRAP_ADMIN_EMAIL=admin@realboom.com \
  java -jar build/libs/realboom-uam-0.0.1.jar

# 3. ConfigService: Flyway V1-V10 run on the real database
cd Rider_ConfigService && SPRING_PROFILES_ACTIVE=dev,postgres CONFIG_POSTGRES_URL=jdbc:postgresql://localhost:5432/railcab_config \
  CONFIG_POSTGRES_USERNAME=rider CONFIG_POSTGRES_PASSWORD=rider JWT_SECRET=... RIDER_INTERNAL_SERVICE_TOKEN=... \
  java -jar build/libs/realboom-config-service-0.0.1.jar

# 4. Gateway: postgres profile only (the dev profile switches the rate limit off), no Eureka, Redis on localhost
cd Rider_ApiGateway && SPRING_PROFILES_ACTIVE=postgres GATEWAY_DISCOVERY_ENABLED=false UAM_POSTGRES_URL=jdbc:postgresql://localhost:5432/railcab_uam_e2e \
  UAM_POSTGRES_USERNAME=rider UAM_POSTGRES_PASSWORD=rider JWT_SECRET=... GATEWAY_FORWARD_KEY=... RIDER_CONFIG_SERVICE_URL=http://localhost:9102 \
  REDIS_HOST=localhost NMS_INTERNAL_API_KEY=local-nms-key EUREKA_USERNAME=x EUREKA_PASSWORD=x java -jar build/libs/realboom-api-gateway-1.0.0.jar

# 5. DMS (optional). It needs the Mongo auto-configuration excluded (copy MONGO_AUTOCONFIG_EXCLUDE from Devops/Jenkins-files/realboom/QA/DMS/Jenkinsfile)
#    and RAILCAB_DMS_SECURITY_PRIVILEGED_ROLES=SUPER_ADMIN, otherwise only the account that uploaded a PDF/screenshot can open it.
cd Rider_DMS && SPRING_PROFILES_ACTIVE=dev DMS_PERSISTENCE_PROVIDER=postgres DMS_POSTGRES_JDBC_URL=jdbc:postgresql://localhost:5432/railcab_dms \
  DMS_POSTGRES_USERNAME=rider DMS_POSTGRES_PASSWORD=rider SPRING_AUTOCONFIGURE_EXCLUDE="$MONGO_AUTOCONFIG_EXCLUDE" GATEWAY_FORWARD_KEY=... \
  DMS_DOWNLOAD_TOKEN_SECRET=local-e2e-dms-download-secret-0123456789 DMS_LOCAL_ROOT=/some/folder DMS_STORAGE_PROVIDER=local \
  RAILCAB_DMS_SECURITY_PRIVILEGED_ROLES=SUPER_ADMIN java -jar build/libs/realboom-dms-0.0.1.jar
```

## 4. Stage 1: the backend through the gateway
```bash
cd realboom-qa/e2e-local
E2E_BUILD=1 node stage1.mjs        # about 100 checks: publish (UI + API runs), every read endpoint, test sets, documents, studio, endpoint inventory, privileges
node login-rate-limit.mjs          # bad logins from one client, then from several (X-Forwarded-For), 429 headers
node login-burst.mjs               # 40 parallel logins from 40 clients: 20 reach UAM, 20 get 429, the circuit breaker stays closed
```
`stage1.mjs` expects a fresh set of runs each time: raise `E2E_BUILD` on every repeat. Its "overview counts the API scenarios" check compares with one run, so it reports FAIL from the second repeat on (the totals add up): that is the script, not the product.

Studio cases through the real runner:
```bash
cd realboom-qa
export TEST_ENV=local QA_ADMIN_USERNAME=admin@realboom.com QA_ADMIN_PASSWORD='Local#Admin1234'
node scripts/studio-sync.mjs --base-url http://localhost:9101
./gradlew :qa-api:test -Penv=local -Ptags=@studio       # gateway.url and uam.url come from env/local.properties
JOB_NAME=e2e-studio BUILD_NUMBER=1 TAGS=@studio node scripts/qa-publish.mjs --base-url http://localhost:9101 --env local \
  --input qa-api/build/reports/cucumber/cucumber.json
```

## 5. Stage 2: the portal in a real browser
Rider_Web's `public/federation.manifest.json` points at the live ops host, so a local browser waits about 30 s for remote entries that never answer, and would send requests to that host. Block it:
```bash
node e2e-local/gateway-forwarder.mjs &                       # 8999 -> 9101
cd Rider_Web && npm start                                    # http://localhost:4200
export QA_OPS_WEB_URL=http://localhost:4200 QA_ADMIN_USERNAME=admin@realboom.com QA_ADMIN_PASSWORD='Local#Admin1234'
export QA_UI_CHROME_ARGS='--host-resolver-rules=MAP ops.pasupukumkuma.net ~NOTFOUND'
cd realboom-qa && ./gradlew :qa-ui:test -Penv=local -Ptags="@riderweb and (@ROU_RW_027 or @ROU_RW_032 ... )"   # the /qa/* rows of data/screens-riderweb.csv
```
Real-data flows (Chrome DevTools driver, no Selenium): `visit-qa-screens.mjs` (every QA screen, console errors, failed calls, screenshots), `studio-ui.mjs`, `apidoc-save.mjs`, `testset-ui.mjs`.

To see the screenshot / PDF viewer work, the portal must serve `/api/` the way production nginx does (the dev server has no `/api` proxy, so the relative DMS download link returns the app's own HTML and the image looks broken):
```bash
cd Rider_Web && npx ng build --configuration development --output-path dist/e2e-local      # about 90 s
node ../realboom-qa/e2e-local/portal-sim.mjs &               # 4200: built files + /api -> gateway; stop `npm start` first (port 4200 is the only origin the gateway's CORS allows)
node ../realboom-qa/e2e-local/evidence-open.mjs              # opens a run in System > QA automation and clicks "QA document"
```
Allure report of the browser run: `sh realboom-qa/scripts/allure-report.sh` (needs Java and internet the first time), open `realboom-qa/build/allure-report/index.html` over a web server.

## 6. Stop everything
Stop the Java processes (UAM, gateway, ConfigService, DMS), the node forwarders and the dev server. The compose containers can stay. Drop the throwaway databases with
`DROP DATABASE railcab_config; DROP DATABASE railcab_uam_e2e;` when you no longer need them.

## 7. What this run found (2026-10-26)
| # | Finding | Status |
|---|---|---|
| 1 | Syncing the whole privilege catalog (about 1,250 rows) took more than 10 s (one SELECT and one UPDATE per row), so the gateway's 10 s limit answered 503 although the work finished | fixed: bulk preload + JDBC batching, now about 0.8 s (`QaEndpointJpaAdapter`, `application-postgres.properties`) |
| 2 | The real catalog has legacy entries such as `GET /api/v1/**`; the endpoint matcher let them claim every unknown call, so undocumented endpoints were never reported | fixed: a wildcard entry needs 3 fixed segments to match (`QaEndpointMatcher`) |
| 3 | Login rate limit ran inside the circuit breaker: a burst opened the UAM breaker and every request got a 503 instead of a 429 (and other UAM calls failed too) | fixed: limiters run before the breaker on the login and auth routes (`RouteConfig`) |
| 4 | API documents screen listed only "undocumented": the catalog writes modules in capitals, the screen accepted lower case only | fixed: module codes are lower-cased, the inventory is still asked with the catalog name (`qa-api-documents`) |
| 5 | Screen test flagged `java.lang.AssertionError` (a stored failure message) as an untranslated key | fixed (`ScreenInspector`) |
| 6 | DMS only lets the uploader open a document unless `railcab.dms.security.privileged-roles` is set (empty everywhere): other staff get 403 on QA PDFs and screenshots even with both DMS privileges | open: set `RAILCAB_DMS_SECURITY_PRIVILEGED_ROLES` (documented in `realboom-qa/README.md`) |
| 7 | Rider_Web waits about 30 s at start-up when the remote hosts in `federation.manifest.json` do not answer; no timeout or fallback | open (Rider_Web) |
| 8 | Smaller: first load of some QA screens asks the same endpoint twice; "Run" with the Jenkins trigger off shows a generic "could not be started" (the backend says "not switched on") | open |
