# Test automation plan (enterprise)

Scope: the whole RealBoom suite: Rider_* services (UAM, DMS, NMS, gateway, ride, dispatch, pricing, payment, wallet, ...), the matrimony API, the matrimony customer app, the ops portal, and the web/admin portals.
Project: `realboom-qa/` (Java 21, Gradle). Decisions: run from a developer machine for now (no QA server yet); JMeter for load.

## 1. Principles
- Most tests are API tests (fast, stable). Selenium covers only the journeys a user would notice.
- One separate test project, owned by QA, not tests mixed into each service.
- Tests never point at the pilot or production database. Load numbers from a laptop are relative, not capacity figures.

## 2. Layers
| Layer | Tool | Scope | When |
|---|---|---|---|
| Unit | JUnit 5 + JaCoCo | single classes | every build (UAM stage `Test and Coverage`) |
| API / contract | Cucumber + REST Assured | UAM, DMS, NMS, gateway, matrimony API, Rider services | every deploy |
| UI end-to-end | Cucumber + Selenium 4 | customer app, ops portal, web/admin | nightly, before release |
| Load | Apache JMeter (headless) | sign-in/OTP, search, interest, chat, upload | weekly, before release |
| Security | Trivy, ZAP baseline, manual Burp/ZAP tests | whole system | every deploy / before pilot |

## 3. Coverage by system (build in this order)
1. **Platform:** UAM (login, refresh, logout-everywhere, roles/privileges, OTP rate limit), gateway (401/403 on every protected route), DMS (upload type/size, access by another user), NMS (templates, preferences, failure retry).
2. **Matrimony:** profile, search filters, interests, messaging rules, block/report, privacy, membership; ops: review, photo verification, activation, plans, story moderation, audit. Access control (IDOR between `cust-a` and `cust-b`, customer calling ops endpoints). Source of scenarios: `docs/PILOT_TEST_SCRIPT.md` (ids A1-E8 become tags).
3. **Rider services:** ride, dispatch, pricing, payment, wallet, customer, driver earnings, location, train, onboarding, workflow, audit.
4. **Portals (UI):** web, admin, wallet web, reports web.

## 4. Hard problems to solve early
- **OTP in tests:** a QA profile with a fixed OTP for test numbers, or sinks (MailHog for e-mail, a stub for SMS). Never in production.
- **Test data:** each run creates uniquely named users and cleans up; a seed script creates the base roles/accounts.
- **Flaky UI tests:** explicit waits (no sleeps), `data-testid` on key elements, one retry, a quarantine tag.

## 5. Evidence for the client
Produced by every run, no extra licence: Allure report (steps, trends), Cucumber feature files as living documentation, a screenshot after every UI step, request/response attachments with passwords/tokens/OTPs masked (`EvidenceFilter`), JMeter HTML dashboard, JaCoCo coverage, Trivy/ZAP reports. UI videos (Selenoid or selenium/video) arrive with the Grid in phase 3. Failed and skipped tests stay in the pack. Use test accounts only.

## 6. Load test design (JMeter)
Plans in `realboom-qa/qa-load/jmeter`, run headless by `run-load.sh`, HTML dashboard per run. Scenarios: sign-in/OTP, search, open profile, send interest, chat, photo upload. Models: baseline (about 30 users, test E5), ramp to 5x, spike, 8-hour soak. Budgets (agree first): p95 under 800 ms for APIs and under 3 s for pages, errors under 1%, no container above 80% memory / 70% CPU. From a laptop keep to 50-100 virtual users.

## 7. CI
One Jenkinsfile stage set: checkout, refresh QA stack, smoke API (5 min), full API, UI in parallel, publish Allure + dashboards, notify. Gates: smoke before promotion to QA, regression green before release, load against budgets. Same `-Penv=` switch as local so a QA server needs no test changes.

## 8. Phases
| Phase | Weeks | Result |
|---|---|---|
| 0 Foundation | 1 | project, config, UAM client, Allure, local stack (**scaffolded**) |
| 1 Platform API | 2-3 | UAM, gateway, DMS, NMS: about 60 scenarios on every deploy |
| 2 Matrimony API + ops, IDOR/role tests | 3-6 | pilot script sections A, D, E4 automated |
| 3 UI journeys | 6-10 | about 25 stable scenarios; Selenium Grid + video |
| 4 Rider services + portals | 8-14 | remaining services and portals |
| 5 Load and soak | 10-14 | JMeter baseline, stress, soak against budgets |
| 6 Hardening | ongoing | flake triage, data reset, coverage dashboard, ownership |
Estimate: 14-16 weeks for the full suite with one automation engineer plus part-time developer support (test hooks, `data-testid`).

## 9. Risks
- Local machine capacity (the full stack needs roughly 10-12 GB RAM for Docker): start only the services under test.
- Agent and associate roles are incomplete in the backend (pilot script B, C): their tests fail until built.
- A slow UI suite: keep UI tests to the critical journeys.
