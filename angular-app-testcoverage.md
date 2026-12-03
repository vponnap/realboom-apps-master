Rider_Web:
=============================== Coverage summary ===============================
Statements   : 98.19%
Branches     : 93.23%
Functions    : 97.03%
Lines        : 98.59% ( 7426/7532 )
(21-10-2026, full run: 112 spec files, 1707 tests, 0 failures, 0 skipped; 181 source files)
Only area below 95%: shared 92.4% lines (api-endpoints.ts is dead code that nothing imports).


matrimonial-web-customer:
=============================== Coverage summary ===============================
Statements   : 99.51% ( 2455/2467 )
Branches     : 97.48% ( 1202/1233 )
Functions    : 99.47% ( 755/759 )
Lines        : 99.75% ( 2061/2066 )

matrimonial-web-ops:
=============================== Coverage summary ===============================
Statements   : 99.14% ( 2447/2468 )
Branches     : 96.57% ( 1211/1254 )
Functions    : 99.26% ( 806/812 )
Lines        : 99.42% ( 2090/2102 )

realboom-reports-web:
=============================== Coverage summary ===============================
Statements   : 97.85% ( 10668/10902 )
Branches     : 91.92% ( 3152/3429 )
Functions    : 95.6% ( 1521/1591 )
Lines        : 98.35% ( 7961/8094 )
(21-10-2026, full run: 679 tests, 0 failures, 0 unhandled errors; thresholds 97/91/95/98 set in angular.json)

realboom-wallet-web:
=============================== Coverage summary ===============================
Statements   : 98.82% ( 3622/3665 )
Branches     : 90.85% ( 1759/1936 )
Functions    : 99.62% ( 1069/1073 )
Lines        : 99.8% ( 3102/3108 )

Rider_AdminWeb:
=============================== Coverage summary ===============================
Statements   : 38.25% ( 4072/10645 )
Branches     : 53.34% ( 2127/3987 )
Functions    : 40.08% ( 780/1946 )
Lines        : 43.72% ( 3027/6923 )

Rider-angular-common:
=============================== Coverage summary ===============================
Statements   : 95.81% ( 229/239 )
Branches     : 88.14% ( 171/194 )
Functions    : 95.34% ( 41/43 )
Lines        : 95.67% ( 221/231 )


Backend (JaCoCo):

Rider_UAM (20-10-2026, before lombok.config excluded generated code; 1 known failing test, FlywayMigrationValidationTest, since fixed):
=============================== JaCoCo total ===============================
Instructions : 51% ( 25326 covered / 49541, 24215 missed )
Branches     : 51% ( 1383 covered / 2711, 1328 missed )
Lines        : 47.2% ( 4508 covered / 9556, 5048 missed )
Methods      : 46.9% ( 1191 covered / 2542, 1351 missed )
Classes      : 58.2% ( 404 covered / 694, 290 missed )
Weakest packages (instructions): identity.keycloak 2%, securitypolicy 2%, application.client 3%, permissions 4%, userpreference 5%, identity.oidc 5%, orgstructure.adapter.in 7%, application 8%, lockout 9%, usercredentials 9%, mfa 10%, common 16%, refreshToken 13%, identity 13%. All *.repository.jpa / *.repository.mongo adapters 0-6%.
Best: metrics 99%, time 96%, orgstructure.domain 94%, registration 93%, orgstructure.application 87%, cache 85%, orgstructure.adapter.out 85%.

Rider_DMS (20-10-2026, 276 tests, 1 failing: RailCabDmsApplicationTests.contextLoads needs a running MongoDB):
=============================== JaCoCo total ===============================
Instructions : 71% ( 10770 covered / 15021, 4251 missed )
Branches     : 66% ( 650 covered / 981, 331 missed )
Lines        : 67.7% ( 2048 covered / 3025, 977 missed )
Methods      : 65.4% ( 513 covered / 784, 271 missed )
Classes      : 81.0% ( 149 covered / 184, 35 missed )
Weakest packages (instructions): document.api 0%, document.audit.postgres 0%, observability 0%, common.lock.mongo 0%, common.lock.postgres 0%, document.audit.mongo 0%, documenttype.config 15%, common.dto 16%, storage.gcp 16%, storage.azure 10%, centralaudit.mongo 26%, storage.minio 36%, storage.aws 31%, document.dto 34%, config 47%.
Best: storage.encryption 99%, documenttype.adapter.out.cache 98%, lifecycle.application 98%, documenttype.domain 97%, documenttype.application 96%, document.application 92%, documenttype.adapter.in 100%, lifecycle.adapter.in 100%.
Below the 70% floor: branches (66%), lines (67.7%), methods (65.4%).

Rider_NMS (21-10-2026, 291 tests, 1 failing + 8 skipped: WebClientTracingIntegrationTest needs a running MongoDB):
=============================== JaCoCo total ===============================
Instructions : 67% ( 12429 covered / 18543, 6114 missed )
Branches     : 55% ( 616 covered / 1114, 498 missed )
Lines        : 66.4% ( 2450 covered / 3687, 1237 missed )
Methods      : 58.5% ( 482 covered / 824, 342 missed )
Classes      : 71.4% ( 135 covered / 189, 54 missed )
Weakest packages (instructions): all channel providers at 0% (email, fcm, whatsapp, inapp, whatsapp.twilio, whatsapp.digimile, email.smtp, sms.twilio, email.ses), adapters.in.web template/device/event/broadcast/inapp/search/message/scheduling 0%, email.mailgun 20%, whatsapp.meta 19%, infrastructure.config 33%, shared 25%, persistence.mongo 55%, persistence.jpa 60%, integration.uam 60%.
Best: application.security 97%, application.dto 97%, domain.model 96%, infrastructure.cache 96%, adapters.in.messaging 95%, sms.digimile 93%, application.usecase.support 88%, application.usecase 74%.
Below the 70% floor: instructions are at 67%, branches 55%, lines 66.4%, methods 58.5%.

Rider_ApiGateway (21-10-2026):
=============================== JaCoCo total ===============================
Instructions : 54% ( 6353 covered / 11757, 5404 missed )
Branches     : 57% ( 600 covered / 1041, 441 missed )
Lines        : 56.2% ( 1193 covered / 2123, 930 missed )
Methods      : 42.4% ( 223 covered / 526, 303 missed )
Classes      : 61.8% ( 47 covered / 76, 29 missed )
Weakest packages (instructions): config 0% (largest gap: 244 instructions), auth.security 0%, web 0%, privilege.repository.mongo/jpa 0%, privilege.persistence.jpa 0%, identity.repository.mongo/jpa 0%, common.dto 0%, auth.provider 30%, auth.util 35%.
Best: filter.response 97%, filter 92%, auth.filter 91%, audit 88%, privilege 86%, time 78%.
Below the 70% floor: all five measures.

Rider_SearchAPI (21-10-2026):
=============================== JaCoCo total ===============================
Instructions : 74% ( 3734 covered / 5028, 1294 missed )
Branches     : 74% ( 343 covered / 460, 117 missed )
Lines        : 75.7% ( 637 covered / 842, 205 missed )
Methods      : 63.5% ( 155 covered / 244, 89 missed )
Classes      : 75.0% ( 45 covered / 60, 15 missed )
Weakest packages (instructions): shared 0%, api 0%, api.dto 0%, common.dto 0%, security 40%, service 43%, indexing 50%.
Best: model 100%, elastic 97%, query 97%, provider.solr 92%, provider.elasticsearch 87%, scope 83%.
Above the 70% floor on instructions, branches and lines; below it on methods (63.5%).

Rider_WorkflowService (21-10-2026):
=============================== JaCoCo total ===============================
Instructions : 81% ( 14144 covered / 17454, 3310 missed )
Branches     : 67% ( 1295 covered / 1925, 630 missed )
Lines        : 80.6% ( 2237 covered / 2775, 538 missed )
Methods      : 81.0% ( 506 covered / 625, 119 missed )
Classes      : 86.1% ( 124 covered / 144, 20 missed )
Weakest packages (instructions): controller 10%, integration.dms 40%, flowable 56%, exception 57%, config 72%, notification 76%.
Best: security 96%, dto 93%, changerequest 91%, allocation 91%, callback 88%, service 84% (largest package, 313 instructions missed).
Above the 70% floor on instructions, lines, methods and classes; below it on branches (67%; controller 6%, integration.dms 15%, flowable 36%).

Rider_OnboardingService (21-10-2026):
=============================== JaCoCo total ===============================
Instructions : 44% ( 4298 covered / 9733, 5435 missed )
Branches     : 33% ( 253 covered / 752, 499 missed )
Lines        : 43.6% ( 816 covered / 1871, 1055 missed )
Methods      : 40.9% ( 167 covered / 408, 241 missed )
Classes      : 54.1% ( 40 covered / 74, 34 missed )
Weakest packages (instructions): integration.dms 0%, repository.jpa 0%, integration.dms.dto 0%, integration.workflow.dto 0%, controller 3%, answers 5%, integration.nms 9%, exception 10%, security 26%, integration.workflow 33%, service 46% (largest: 177 instructions missed), integration.provisioning 67%.
Best: domain 100%, dto 79%, config 78%.
Below the 70% floor: all five measures (lowest: branches 33%).

Rider_AuditService (21-10-2026):
=============================== JaCoCo total ===============================
Instructions : 93% ( 8280 covered / 8868, 588 missed )
Branches     : 78% ( 704 covered / 893, 189 missed )
Lines        : 91.7% ( 1302 covered / 1420, 118 missed )
Methods      : 92.7% ( 279 covered / 301, 22 missed )
Classes      : 97.5% ( 79 covered / 81, 2 missed )
Weakest packages (instructions): common 30%, audit (bootstrap) 37%, adapter.in.scheduler 54%, adapter.out.lock 80%, config.security 90%.
Best: adapter.in.web 98%, application 95% (largest package), adapter.out.persistence.jpa 96%, domain 93%, persistence.mongo 93%, time 93%.
Meets the 90% target on instructions, lines, methods and classes; branches are above the 70% floor but below target (78%).

Rider_ConfigService (21-10-2026):
=============================== JaCoCo total ===============================
Instructions : 85% ( 10160 covered / 11848, 1688 missed )
Branches     : 73% ( 727 covered / 983, 256 missed )
Lines        : 84.9% ( 1758 covered / 2070, 312 missed )
Methods      : 85.9% ( 471 covered / 548, 77 missed )
Classes      : 93.8% ( 136 covered / 145, 9 missed )
Weakest packages (instructions): content.faq 57%, config.config 61% (branches 27%), content.appversion 64%, common 71%, lock 74%, content 82%.
Best: 100% in metrics, publicapi, city.repository, setting.model, definition.model, city.dto, definition.persistence, city.persistence, outbox.persistence; internal 98%, time 96%, security 95%, setting 93% and content.banner 93%.
Above the 70% floor on every measure; below the 90% target on instructions, branches, lines and methods.

matrimonial-api (21-10-2026; screenshot showed only the lower part of the package list):
=============================== JaCoCo total ===============================
Instructions : 55% ( 21196 covered / 38190, 16994 missed )
Branches     : 51.8% ( 1330 covered / 2568, 1238 missed )
Lines        : 51.7% ( 4365 covered / 8437, 4072 missed )
Methods      : 47.2% ( 898 covered / 1904, 1006 missed )
Classes      : 51.4% ( 265 covered / 516, 251 missed )
Weakest packages seen (instructions): controller.account, controller.agent, controller.match, controller.search, controller.ops.customer, controller.ops.agent all 0%, controller.messaging 27%, controller.payment 34%, controller.interest 53%, controller.internal 58%, controller.ops.review 67%.
Best seen: service.matchmaking 100%, service.story 98%, service.workflow 97%, domain 95%, service.referral 94%, service.profile 93%, service.moderation 91%, service.ratelimit 90%.
Below the 70% floor: all five measures; the largest codebase of the backend services (8437 lines).

Rider_TrainService (21-10-2026; Postgres migration tests failed in this run: embedded PostgreSQL could not start):
=============================== JaCoCo total ===============================
Instructions : 67% ( 30922 covered / 45948, 15026 missed )
Branches     : 51.7% ( 1875 covered / 3628, 1753 missed )
Lines        : 70.1% ( 5363 covered / 7649, 2286 missed )
Methods      : 75.5% ( 1198 covered / 1587, 389 missed )
Classes      : 80.0% ( 337 covered / 421, 84 missed )
Weakest packages (instructions): admin.report 3%, admin.dashboard 3%, admin.refund 8%, admin.account 7%, admin.traveluser/admin.traveller 9%, admin.*.dto 0-26%, account.dto 21%, reconciliation.dto 15%, config 45%, traveller 47%, cancellation 41% (largest gap, 310 instructions missed), booking 46%, account 40%.
Best: 100% on most persistence/dto packages; booking.repository 98%, account.repository.mongo 99%, commission.repository.mongo 98%, webview 97%, admin.uam 97%, search 93% (845 lines), security 93%, reportjob 90%.
Lines meet the 70% floor (70.1%); instructions (67%) and branches (51.7%) are below it.

Rider_WalletService (21-10-2026): report shows 0% on everything (27291 of 27291 instructions missed). This is NOT real coverage: the full test run crashed the test JVM (exit value -1073741819 = native access violation), so JaCoCo never wrote its data. A single test class run with coverage (AlertIntegrationTest) did write 841 KB of execution data. Needs the crash found before any number is meaningful.


Commands (one word, no spaces):
  Angular app:   npm run test:coverage            (report: coverage/index.html)
  Backend:       ./gradlew clean coverage; start build\reports\jacoco\test\html\index.html

