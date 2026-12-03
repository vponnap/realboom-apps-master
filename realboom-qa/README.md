# realboom-qa

Test automation for the whole RealBoom suite: API (Cucumber + REST Assured), browser (Cucumber + Selenium), load (JMeter).
Plan and phases: `../docs/TEST_AUTOMATION_PLAN.md`.

| Folder | What |
|---|---|
| `qa-core` | Settings (`Config`), UAM client, evidence filter that masks secrets |
| `qa-api` | Cucumber features and steps for the REST APIs (`src/test/resources/features/<service>/`) |
| `qa-ui` | Cucumber + Selenium browser tests |
| `qa-load` | JMeter plans (`jmeter/*.jmx`) and `run-load.sh` |
| `env` | One `.properties` file per environment: `local`, `qa`, `pilot` |
| `docker` | Helpers for the tests (MailHog for e-mail OTPs) |

## Run it locally
1. Start the stack you want to test (UAM at least). Infrastructure only: `docker compose -f ../docker-compose.integration.yml up -d`, then start UAM.
2. Optional, for scenarios that need a real account (never put these in a file):
   ```powershell
   $env:QA_ADMIN_USERNAME = "admin@realboom.com"; $env:QA_ADMIN_PASSWORD = "<password>"
   ```
3. Run:
   ```
   ./gradlew :qa-api:test                    # API tests against env/local.properties
   ./gradlew :qa-api:test -Ptags="@smoke"    # only smoke scenarios
   ./gradlew :qa-ui:test                     # browser tests (needs Chrome; add -Dui.headless=false to watch)
   ./gradlew :qa-api:test -Penv=qa           # against env/qa.properties
   ```
   Scenarios that need credentials are **skipped**, not failed, when `QA_ADMIN_*` is not set. The OTP-limit scenario is skipped unless `QA_OTP_TEST_PHONE` is set; it sends real SMS unless your environment uses an SMS stub, so use a number you control.
   Matrimony scenarios that act as a customer need `QA_CUSTOMER_A_USERNAME` / `QA_CUSTOMER_A_PASSWORD` (a test customer with a password); `B` works the same. They skip without them.
   Services expected at (change in `env/local.properties`): UAM 9103, DMS 9104, NMS 9111, gateway 9101.
4. Report with screenshots and request/response evidence (install Allure once: `scoop install allure` or `npm i -g allure-commandline`):
   ```
   allure serve build/allure-results
   ```
   Plain Cucumber page: `qa-api/build/reports/cucumber/cucumber.html`.
   Old results pile up in `build/allure-results`: run `./gradlew clean` first when you want a report of one run only.
5. Client evidence pack: after the runs, `./gradlew evidencePack -Penv=local` writes `build/evidence/realboom-evidence-<env>-<date>.zip` (Allure results, Cucumber pages, load dashboards). It includes failed and skipped scenarios on purpose.
6. Load test (JMeter on PATH): `qa-load/run-load.sh uam-login` and open the printed dashboard.

## Adding tests
- New API area: add `src/test/resources/features/<service>/<name>.feature` and a steps class in `com.realboom.qa.api`. Reuse `UamClient`-style helpers from `qa-core`.
- Tag scenarios with the pilot script id (`@A10`) and `@smoke` / `@regression`.
- Every request goes through `EvidenceFilter`, which masks passwords, tokens and OTPs in the report. Never log secrets yourself.
- Use only test accounts and a test database. Never point these tests at production.

## Publishing results to the portal (`scripts/qa-publish.mjs`)
After the tests, the Jenkins stage **Publish to portal** runs `node scripts/qa-publish.mjs` (Node 20+, no npm packages) in a Node container. It reads the Cucumber JSON reports (`qa-api|qa-ui/build/reports/cucumber/cucumber.json`), builds a per-run PDF "QA document" (`build/reports/qa-run-<env>-<build>.pdf`, also archived), uploads the PDF to the DMS (category `qa-runs`, owner = the signed-in QA admin), sends the run to `POST /api/v1/config/qa/runs`, and publishes `docs/TEST_AUTOMATION_PLAN.md` and `docs/PILOT_TEST_SCRIPT.md` via `POST /api/v1/config/qa/documents`. Failure messages are masked (tokens, passwords, OTPs become `***`). One build with both qa-ui and qa-api results is published as two runs (workspace `UI` and `API`); each scenario carries its `tcId`, `testKey`, `app`, `module` and `subModule` (worked out from its tags), and the run carries `suite` (`SUITE` or from the tags), `release` (`RELEASE`; empty = the portal names it, like `QA_REG_OCT26_R2`), `testSetId` and `triggeredBy`. See `docs/QA_DASHBOARD_DESIGN.md`.
- **Jenkins parameters:** `UPLOAD_RESULTS` (default true) and `BASE_URL` (the gateway, default `http://localhost:9101`). The stage uses the credential `qa_admin_creds` (a user holding the `CONFIG_QA_*` and DMS upload privileges) and is non-fatal: a portal outage makes the build UNSTABLE, never hides the results.
- **Environments:** only `dev`, `qa`, `uat`, `local` and `pilot` upload. `live` and `production` are refused.
- **Locally:** `node scripts/qa-publish.mjs --dry-run --env local` prints the payload and writes the PDF without any network. Real upload: set `QA_ADMIN_USERNAME` / `QA_ADMIN_PASSWORD` (environment only, never arguments) and pass `--base-url http://localhost:9101 --env qa`. Other options: `--input <cucumber.json>` (repeatable), `--tags`, `--pdf`, `--docs-dir`.
- **Tests of the script:** `node --test scripts/` (no Gradle needed).
- **Where to look:** Rider_Web, System > QA automation (runs, run detail with failures first, QA document PDF, test plan and pilot script).

## The Allure report on the web (steps, screenshots, timings)
The QA Jenkins jobs (not live) build the Allure HTML report in the stage **Allure report** (`scripts/allure-report.sh`: downloads the Allure command line once, then `allure generate`). It appears on the build page as **AllureReport** (HTML Publisher; see `Devops/Jenkins-files/realboom/JENKINS_PLUGINS.md` for the Jenkins script-blocking setting). Set the job parameters `REPORT_DIR` (a folder nginx publishes) and `REPORT_BASE_URL` to also copy it there (last 30 builds per environment kept; nginx snippet with a password: `Devops/Jenkins-files/realboom/nginx-qa-reports.conf.snippet`). The link is sent with the run (`REPORT_URL` -> `reportUrl`) and the QA screens in Rider_Web show an **Open full report** button. Locally: `sh scripts/allure-report.sh` (needs Java), then open `build/allure-report/index.html` through a web server (or just `allure serve build/allure-results`).

## Run it all on your own machine
`docs/QA_LOCAL_E2E_RUNBOOK.md` and `e2e-local/`: UAM, gateway, ConfigService and DMS on a local Postgres, the publish script, the studio runner, the login rate limit and the portal in a real browser. Set `QA_UI_CHROME_ARGS` (semicolon separated Chrome switches, for example `--host-resolver-rules=MAP ops.example.com ~NOTFOUND`) when the app under test calls a host that must not be reached.

## Screenshots in the portal
Every UI scenario saves ONE screenshot (its final state, or the failure screenshot when it failed) as a file in `qa-ui/build/qa-evidence` and attaches only a small pointer to the Cucumber result (`Hooks`). `qa-publish.mjs` uploads the files to the DMS (category `qa-evidence`, at most 600 per run, 2 MB each), puts `evidence: [{documentId, kind, name}]` on the scenario and never sends the image data or local file paths to the portal; the Rider_Web QA screens show them as "Screenshot" links. Personal data is blurred first where masking is on; `live` never uploads screenshots. A screenshot problem never fails a scenario or stops a publish (it only turns the stage yellow).
**Who can open them:** the DMS lets only the account that uploaded a document (the QA admin of the Jenkins credential) open it, unless the user's role is listed in the DMS setting `railcab.dms.security.privileged-roles` (environment variable `RAILCAB_DMS_SECURITY_PRIVILEGED_ROLES`, for example `SUPER_ADMIN`; empty by default). Staff who read the QA screens need that setting and the DMS privileges `DMS_DOCUMENT_METADATA_READ` and `DMS_DOCUMENT_DOWNLOAD_URL`, otherwise the run PDF and the screenshots answer 403 "Access not allowed" (checked locally, `docs/QA_LOCAL_E2E_RUNBOOK.md`). The full step-by-step set of screenshots stays in the Allure report.

## Test case studio (API tests written in the portal)
Staff write single-request API test cases in the portal (QA Automation > Test case studio; design: `docs/QA_DASHBOARD_DESIGN.md` section 8). The Jenkins stage **Studio cases** runs `node scripts/studio-sync.mjs`, which fetches the enabled cases and writes `qa-api/src/test/resources/features/studio/studio-cases.feature` (generated, git-ignored, one scenario per case, tags `@studio @ROU_ST_nnn @<module> @regression|@smoke`). `StudioSteps` sends each request through the gateway as the chosen account and checks every assertion (`StudioRequest` / `StudioAssertions` in qa-core refuse unsafe paths, forbidden headers and secrets again before anything is sent). Run only them: `TAGS=@studio`. Never on live or production. Without a portal, test the generator with `node scripts/studio-sync.mjs --input cases.json --out ...`.

## Detail pages (screens that need an id)
Pages like `/admin/change-requests/{id}` are test cases too (`@detail`). The catalog line says where to get a real id: the columns after `area` are `access` and `idSource`, for example `member,GET /api/v1/uam/users?page=0&size=1 | $.responseObject.content[0].id` (a read-only list call under `/api/` and the JSON path of the first record's id; design: `docs/QA_DASHBOARD_DESIGN.md` section 9). The step calls it as the QA admin (customer A for the customer app), opens the screen with that id and applies the normal checks. No record = the scenario is skipped; a failing list call fails it (with the status, never the answer). Nothing is created, and detail scenarios never run on live. To add one: append a catalog line with `{id}` in the path and its `idSource`, run `node scripts/gen-screen-features.mjs`. Check an id source by hand with the same call through the gateway. `IdSource` (qa-core) and `DetailIds` (qa-ui) have unit tests (`./gradlew :qa-ui:test --tests "*DetailIdsTest"`).

Added so far: Rider_Web 12 (users detail/edit, roles, organizations, applications, clients, security policies, notification templates, application readiness, document type edit, document lifecycle detail, test case studio editor), admin portal 3 (change request detail, setting detail and history), wallet portal 3 (user wallet, agent wallet, journal detail), matrimony ops 1 (subscription plan editor), matrimony customer 1 (member profile).

**Detail pages not covered, and why**
- `/admin/finance/transactions/{id}` and `/invoice` (admin portal), `/payments/invoice/{paymentId}` (Rider_Web): the only list of payments is a POST (`/getall`), and id sources are read-only GETs only.
- `/reports/reports-custom-fields/{id}`, `/reports/reports-config/{id}`, `/reports/system-config/{id}`, `/reports/report-template/{id}` (reports portal): their lists come from the report search service, which is queried with a POST, not a GET list.
- `/nms-templates/edit/{id}`, `/onboarded-users/{id}`, `/workflow/definitions/{key}`, `/workflow/instances/{id}`, `/api-docs/java-doc/{service}` (Rider_Web): the list call and its answer shape were not verified in this pass (each service wraps and pages its lists differently), and an unverified source would only be skipped silently. Add them when the list endpoint and JSON path are confirmed.

## API endpoint inventory
Every API scenario records the endpoints it calls (`EndpointLog` in qa-core, written by `EvidenceFilter`; only method, path and status, ids become `{id}`, no query or body) and attaches the list to its result (`EndpointHooks`). `qa-publish.mjs` sends it with the scenario and, after the runs, syncs the gateway privilege catalog (`Rider_ApiGateway/src/main/resources/privilege.json`, in the Jenkins sparse checkout; `--catalog` to point elsewhere) to the portal, which shows documented vs tested endpoints in **QA Automation > API endpoint inventory**. See `docs/QA_DASHBOARD_DESIGN.md` section 7.

## One test case per screen (UI)
Every screen of a web app is a test case of its own: the catalog `qa-ui/src/test/resources/data/screens-<app>.csv` (tcId, screenKey, path, label, area) is turned into `features/staff/screens-<app>.feature` by `node scripts/gen-screen-features.mjs`. The screen key is the screen's audit key (`system.qa`, `today.overview`; use the real `*_SCREEN_KEY` constant of Rider_Web where there is one) and is what the test checks; `tcId` (`ROU_RW_036`) is its stable number: never rename or renumber either. Each scenario carries `@ROU_RW_036 @riderweb @<area> @screen-<key> @regression @readonly` (area = `@uam`, `@wallet`, `@matrimony`, ...), so it shows up separately in Allure and in the QA portal. To add a screen: append a line with the next free `tcId` to the catalog, run the script, commit both files. `node --test scripts/*.test.mjs` fails when the feature file is out of date. Run them: `./gradlew :qa-ui:test -Ptags="@riderweb"` (or one test, `-Ptags="@screen-wallet.agent_load"` or `-Ptags="@ROU_RW_036"`).
The portals that run inside the staff portal have their own catalogs and numbers: `screens-adminweb.csv` (`ROU_AW_nnn`, tag `@adminweb`), `screens-walletweb.csv` (`ROU_WW_nnn`, `@walletweb`), `screens-reportsweb.csv` (`ROU_RP_nnn`, `@reportsweb`) and `screens-matrimonyops.csv` (`ROU_MO_nnn`, `@matrimonyops`); `screens-riderweb.csv` (`ROU_RW_nnn`) keeps what belongs to Rider_Web itself. A screen belongs to the catalog of the app that owns its code (see the mount path: `/admin/*`, `/wallet/*`, `/reports/*`, `/matrimony/*`), and a path may be in only one staff catalog. `node scripts/check-screen-catalog.mjs` checks the sidebars of Rider_Web, the wallet portal and the matrimony ops portal against the catalogs. Screens that need an id in the address (`/admin/customers/:id`, detail pages) are not in the catalogs yet.
The matrimony customer web app has its own catalog (`screens-matrimonycustomer.csv`, numbers `ROU_MC_nnn`, tag `@matrimonycustomer`): public screens run without signing in (and on live), member screens sign in as `QA_CUSTOMER_A_*` and are skipped when it is not set. The matrimony *ops* screens are part of Rider_Web (federated `/matrimony/*`), so they are in `screens-riderweb.csv` under `@matrimony`.
Each screen is checked for: opens, not sent to sign-in, no error page, no untranslated key such as `nav.items.today`, no script that failed to load. Steps are written as `Entered Data for: …`, `Clicked on: …` (`ActionLog`), and the sweep `all-screens.feature` stays as the quick smoke.

## What the API scenarios cover
Tags per area: `@uam`, `@matrimony`, `@platform` (access control, DMS, sweeps), `@wallet`, `@payment`, `@customer-service`, `@ride`, `@dispatch`, `@pricing`, `@config` (also the QA results screen's endpoints), `@audit`, `@workflow`, `@admin`, `@reports`, `@onboarding`, `@location`, `@train`, `@driver-earnings`, `@nms-safety`, `@search`.
The wallet, payment, customer, ride, dispatch, pricing, config, audit, workflow, admin, reports, onboarding, location, train, driver-earnings, nms-safety and search areas are *safety* checks that never create or change data: calls with no token or a forged token are refused, empty bodies are refused even for the QA admin, unknown ids are not exposed, a customer (`QA_CUSTOMER_A_*`) cannot reach staff areas, and forged payment webhooks are refused (`@webhook`). Run one area with `-Ptags="@wallet"`. Scenarios that need the QA admin or a customer are skipped when those credentials are not set.

UI: `@ui @staff @qa-screen` opens System > QA automation (needs no extra credentials beyond the QA admin).

## Production smoke (`TEST_ENV=live`, `TAGS=@live`)
The Production QA job (`Devops/Jenkins-files/realboom/Production/QA/Jenkinsfile`) looks at the real running addresses every morning (cron `H 6 * * *`) with its defaults. Only the curated `@live` scenarios run: the browser ones sign in and look, and the API ones check that calls with no token or a forged token are refused. Nothing is created, changed or deleted.
- **Personal data:** on `live` every screenshot is blurred first (`ScreenshotMask`: table cells, chips, list rows, typed values, avatars; add `[data-pii]` to anything else, or override with `ui.mask.css`); a screenshot that cannot be blurred is not kept. Set `ui.mask=true` to blur on other environments too.
- **Portal:** the run publishes a pass/fail summary only (`qa-publish.mjs`): no failure text, no PDF, no documents.
- **Guard:** on `live` the job accepts only `TAGS` of `@readonly`, or `@live` (optionally `and @ui`, `and @staff`, ...). Use `@live`, not `@readonly`: `@readonly` also runs the sweeps that read every endpoint as the QA admin, and their response bodies are attached to the report.
- **Account:** use a dedicated read-only QA account in the `qa_admin_creds` Jenkins credential, not the super admin.
- **Failure mail:** set `NOTIFY_EMAIL` (or the Jenkins variable `QA_NOTIFY_EMAIL`) to be emailed when a run is not green.
- Run just this set locally: `./gradlew :qa-ui:test -Penv=live -Ptags="@live"` (browser) or `:qa-api:test`.
