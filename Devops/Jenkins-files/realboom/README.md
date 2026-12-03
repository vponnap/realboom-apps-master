# Jenkins jobs: Develop, QA, UAT and Production

Every job exists once per environment. The four environments run on **separate servers**, so the host ports are the same everywhere
(see `deployment.md`); everything else that names a thing is different, so a container, image, network, volume, database or credential
can never be mistaken for another environment's.

```
Devops/Jenkins-files/realboom/
  Develop/      one folder per job (UAM, ApiGateway, NMS, Web, AdminWeb, Observability, QA, Coverage, AngularCommon ...)
  QA/           the same jobs, for the QA environment          (QA/CREDENTIALS.md)
  UAT/          the same jobs, for user acceptance testing     (UAT/CREDENTIALS.md)
  Production/   the same jobs, for production                  (Production/CREDENTIALS.md)
  deployment.md, nginx*.conf, nginx.md, runbook.md   host-level notes (not jobs)
```

In Jenkins set each job's **Script Path** to `Devops/Jenkins-files/realboom/<Develop|QA|UAT|Production>/<Job>/Jenkinsfile`
(for example `Devops/Jenkins-files/realboom/Production/UAM/Jenkinsfile`). The old paths without the environment folder no longer exist.
Note that `QA/QA/Jenkinsfile` is the QA *automation* job of the QA environment.

## Old job locations (kept for now)

The job files are also still at their old paths (`UAM/Jenkinsfile`, `ApiGateway/Jenkinsfile`, `Coverage/Jenkinsfile` ...), so Jenkins jobs
that still point there keep working. They are the neutral originals: the same as `Develop/` but with the plain names (`realboom-uam-container`,
`realboom_uam`, network `realboom-network`, the `realboom_*` credentials, branch `dev`). Move a job to its environment folder when you are
ready to switch to the prefixed names; the old folders can then be deleted. Change a job in the environment folders **and** its old copy
while both exist, or the two drift apart.

## What differs

| | Develop | QA | UAT | Production |
|---|---|---|---|---|
| Git branch built | `dev` | `qa` | `uat` | `master` |
| Spring profile | `dev` | `dev` | `prod` | `prod` |
| Name prefix (containers, images, network, volume) | `realboom-dev-` | `realboom-qa-` | `realboom-uat-` | `realboom-prod-` |
| Example container | `realboom-dev-uam-container` | `realboom-qa-uam-container` | `realboom-uat-uam-container` | `realboom-prod-uam-container` |
| Docker network | `realboom-dev-network` | `realboom-qa-network` | `realboom-uat-network` | `realboom-prod-network` |
| PostgreSQL container / volume | `realboom-dev-postgres-container` / `realboom_dev_pgdata` | `realboom-qa-...` / `realboom_qa_pgdata` | `realboom-uat-...` / `realboom_uat_pgdata` | `realboom-prod-...` / `realboom_prod_pgdata` |
| Databases | `realboom_dev_uam`, `realboom_dev_nms` ... | `realboom_qa_uam` ... | `realboom_uat_uam` ... | `realboom_prod_uam` ... |
| Redis, Kafka, Elasticsearch, Jaeger, OpenTelemetry collector | `realboom-dev-...` | `realboom-qa-...` | `realboom-uat-...` | `realboom-prod-...` |
| Observability stack (config copy under the environment folder) | `realboom-dev-prometheus`, `-grafana`, `-loki`, `-alloy` ... | `realboom-qa-...` | `realboom-uat-...` | `realboom-prod-...` |
| Jenkins credentials | `realboom_*` (unchanged) | `realboom_qa_*` | `realboom_uat_*` | `realboom_prod_*` |
| Secrets written in the file | old shared dev values | none | none | none |
| QA job `TEST_ENV` default | `dev` | `qa` | `dev` | `live` |

The `prod` Spring profile is used where the service has an `application-prod.properties`. SearchAPI and MatrimonyAPIService have none,
so they stay on `dev` in every environment.

Names that stay the same in all environments: the repository (`realboom-apps`), the `github-token` credential, the `realboom-qa`,
`realboom-selenium`, `realboom-coverage-*` and npm/gradle cache folders, the web build folders (`realboom-wallet-web` ...) and the host ports.

## Before the first deploy of an environment

1. Create the branch (`qa` and `uat` do not exist yet: `git branch qa origin/dev && git push origin qa`, same for `uat`).
2. Create every credential listed in that environment's `CREDENTIALS.md`; a missing one fails the job at start.
3. Deploy order is unchanged: ServiceRegistry, UAM, ApiGateway, NMS and MatrimonyAPIService together, then the web apps.
   All services of an environment are deployed together (the Eureka ids changed with the RealBoom rename).
4. Deploy the environment's Observability job after its services, so it can scrape the `realboom-<env>-*` names.
5. The web jobs still build the `realboom` configuration; the domain each environment is served on is set by that server's nginx and the
   web environment files, not by these jobs.
6. The QA automation project has environment files `dev`, `live`, `qa` and `local` (`realboom-qa/env/*.properties`). Check that
   `qa.properties` holds the hosts of the QA server, and add `uat.properties` (and a `uat` entry in the job's `TEST_ENV` list) for UAT.
7. Check the `application-prod.properties` of each service before the first UAT/Production release (NMS Kafka consumer, OTP exposure, CORS).
