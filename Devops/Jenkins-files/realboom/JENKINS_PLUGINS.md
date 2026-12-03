# Jenkins plugins and tools the jobs need

Worked out from the Jenkinsfiles in `Develop/`, `QA/`, `UAT/` and `Production/` (they use the same steps), not from a running Jenkins.
Nothing here is new: the jobs did not gain any plugin dependency from the environment split or the rename. Install what is missing on
each Jenkins server (one per environment).

## Plugins

| Plugin (id) | Why the jobs need it | Used in |
|---|---|---|
| **Pipeline** (`workflow-aggregator`, brings `workflow-job`, `workflow-cps`, `workflow-basic-steps`, `workflow-durable-task-step`, `pipeline-model-definition`, `pipeline-stage-step`, `pipeline-build-step`) | declarative pipelines: `pipeline`, `stages`, `parameters`, `when`, `post`, `options`, `script`, and the steps `sh`, `dir`, `withEnv`, `timeout`, `catchError`, `writeFile`, `archiveArtifacts`, `echo` | every job |
| **Git** (`git`, `git-client`) | `checkout([$class: 'GitSCM', ... SparseCheckoutPaths, CloneOption])` and "Pipeline script from SCM" | every job |
| **Credentials** (`credentials`), **Credentials Binding** (`credentials-binding`), **Plain Credentials** (`plain-credentials`) | `credentials('id')` in `environment {}` and `withCredentials` with `usernamePassword` and `string` bindings (GitHub token, Postgres, Eureka, JWT and service secrets, SMTP, Razorpay, Grafana) | every job |
| **Workspace Cleanup** (`ws-cleanup`) | `cleanWs()` at the start of the build | about 30 jobs |
| **JUnit** (`junit`) | the `junit` step that publishes test results | Develop/QA/UAT/Production service jobs with `RUN_TESTS`, `QA`, `Coverage` |
| **Gradle** (`gradle`) | `tools { gradle 'gradle-9' }` (a Gradle tool installation) | all Gradle service jobs |
| **Build Timeout** is not needed | `timeout(...)` comes from `workflow-basic-steps` | - |

Bundled with Jenkins and kept enabled: `durable-task`, `scm-api`, `script-security`, `structs`, `ssh-credentials`, `mina-sshd-api-*`.

Recommended, not required: **Pipeline Graph View** (or *Pipeline: Stage View*) for the stage display, **Timestamper**, **AnsiColor**,
**Build Discarder** options come with Pipeline. A **GitHub** or **GitHub Branch Source** plugin is only needed if you want webhook triggers;
the jobs poll nothing and are started by hand or by your own trigger.

Not used, so do not install for these jobs: Docker Pipeline (`docker.image(...)`; the jobs call the `docker` command through `sh`), NodeJS,
Maven, Allure, HTML Publisher, JaCoCo, Email Extension, SonarQube, SSH Agent, Pipeline Utility Steps. Test and coverage reports are archived
with `archiveArtifacts`, Allure results are archived as files and the QA jobs also build the Allure HTML report (stage 'Allure report', `realboom-qa/scripts/allure-report.sh`, shown with HTML Publisher; Jenkins blocks scripts in HTML reports by default, so run Jenkins once with `-Dhudson.model.DirectoryBrowserSupport.CSP="sandbox allow-scripts allow-same-origin; default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; script-src 'self' 'unsafe-inline' 'unsafe-eval'"` or publish the report with nginx, see `nginx-qa-reports.conf.snippet`), and the Code coverage screen in Rider_Web reads the uploaded summary.

## Global Tool Configuration (Manage Jenkins > Tools)

| Tool | Name the jobs ask for | Setting |
|---|---|---|
| JDK | `jdk21` | JDK 21 (an installer such as Adoptium, or a path on the server) |
| Gradle | `gradle-9` | Gradle 9.x (install automatically from gradle.org, or a path) |

Without them every job that has a `tools {}` block fails at once with "Tool type 'gradle' does not have an install of 'gradle-9'" or the
same for `jdk21`.

## Software on the Jenkins server (not plugins)

| Needed by | Package |
|---|---|
| all jobs | `git`, `docker` (the `jenkins` user in group `docker`), `curl`, `openssl`, `python3`, `unzip` |
| Coverage, web apps | no Node on the host: Node 24 runs in the `node:24` container; the Coverage backend runs in `eclipse-temurin:21-jdk-jammy` |
| QA | Selenium runs in the `selenium/standalone-chromium` container; the Gradle build of `realboom-qa` needs the same JDK 21 and Gradle 9 |
| Security Scan stage (optional) | `trivy` (the stage skips itself when it is missing) |
| Production Firebase | `/opt/rider/secrets/firebase-service-account.json` on the server |

## Check what is installed

Manage Jenkins > Script Console:

```groovy
def need = ['workflow-aggregator','workflow-cps','workflow-basic-steps','workflow-durable-task-step','pipeline-model-definition',
            'git','git-client','credentials','credentials-binding','plain-credentials','ws-cleanup','junit','gradle']
def have = Jenkins.instance.pluginManager.plugins.collectEntries { [(it.shortName): it.version] }
need.each { println(have.containsKey(it) ? "OK       ${it} ${have[it]}" : "MISSING  ${it}") }
```

## Install in one go

On a new server, from the command line (replace the path to `jenkins-plugin-cli` or `jenkins.war` as your install needs):

```
jenkins-plugin-cli --plugins workflow-aggregator git credentials credentials-binding plain-credentials ws-cleanup junit gradle \
  pipeline-graph-view timestamper ansicolor
```

or Manage Jenkins > Plugins > Available plugins, tick the same names, **Install**, and restart Jenkins when it asks.

After installing, create the credentials listed in the environment's `CREDENTIALS.md` and set each job's Script Path (see `README.md`).
