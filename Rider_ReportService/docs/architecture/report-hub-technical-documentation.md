# Report Hub Technical Documentation

Date: 2026-06-04  
Project: `Rider_ReportService`

## 1. Overview

Report Hub is the backend platform for report configuration, execution, delivery, and lifecycle tracking.  
It supports scheduled and on-demand report generation across multiple data providers and delivery channels.

Core outcomes:
- Define and manage report configurations per product.
- Execute report jobs with stage-level tracking and retry support.
- Generate product-level reports and merchant-level report batches.
- Generate CSV, XLSX, and PDF files in streaming mode.
- Deliver outputs over S3, SFTP, SMTP, and Mailgun.
- Persist and query metadata for audit, analytics, and operational visibility.

## 2. Technology Stack

- Java 21
- Spring Boot
- MongoDB (hot + archive contexts)
- Dremio (Arrow Flight SQL)
- Redis
- Micrometer + Prometheus + Actuator
- Resilience4j (retry/circuit breaker/time limiter)
- Gradle build system

## 3. Repository Layout

```text
Rider_ReportService/
  src/main/java/com/railcab/reports/
    controller/
    service/
    serviceImpl/
    execution/
    domain/events/
    validation/spec/
    datasources/
    dremio/
    mongo/
    archival/
    dashboard/
    notification/
    stats/
    configuration/
    util/
    xlsx/
    pdf/
  src/main/resources/
    application*.properties
  docs/
    architecture/
    engineering/
    runbooks/
```

## 4. Runtime Architecture

Request/Job entry points:
- API controllers for manual operations.
- schedulers/dispatchers for asynchronous job execution.
- durable Mongo-backed queues for async jobs and merchant report jobs.

Core execution layers:
1. Orchestration layer: delegates use cases (`manual`, `scheduled`, `job command/query`, `download`).
2. Pipeline layer: executes report lifecycle stages.
3. Data layer: provider-specific fetch through datasource factory.
4. Generation layer: format strategy writes output.
5. Delivery layer: artifact staging + channel dispatch.
6. Metadata layer: centralized state transitions and persistence.
7. Queue layer: stores async report jobs and per-merchant report work.
8. Event layer: emits side effects (audit, notifications, metrics, webhook).

Reference docs:
- `docs/architecture/HLD.md`
- `docs/architecture/LLD.md`
- `docs/architecture/report-generation-flow.md`

## 5. Design Patterns in Use

Implemented patterns:
- Pipeline: `execution/ReportExecutionPipeline`
- Strategy/Factory: datasource + format selection
- State: `metadata/ReportsMetadataStateMachine`
- Command: manual flow step runner (`execution/command/*`)
- Policy: retry eligibility (`execution/retry/*`)
- Chain of Responsibility: failure mapping (`execution/failure/*`)
- Specification: request/system-config/archival validation (`validation/spec/*`)
- Domain Events: lifecycle + notification side effects (`domain/events/*`)

Pattern guide:
- `docs/engineering/design-pattern-catalog.md`

## 6. Main Functional Modules

### 6.1 Report Execution

- Manual execution: `ManualReportExecutionService`
- Scheduled execution: `ReportScheduler`, `ReportExecutionPipeline`, `ScheduledReportExecutionService`
- Retry execution: `ReportRetryHandler`
- Job command/query APIs: `ReportJobCommandService`, `ReportJobQueryService`
- Async job worker: `ReportQueuedJobWorker`
- Merchant queue services:
  - `MerchantReportJobService`
  - `MerchantReportBatchBuilderWorker`
  - `MerchantReportJobWorker`
  - `MerchantReportQueueCleanupWorker`

### 6.2 Data Access

- Factory entry: `datasources/factory/DataSourceFactory`
- Mongo provider: `datasources/client/MongoClientProvider`
- Dremio provider: `datasources/client/DremioClientProvider`
- Unified iterator: `util/UnifiedDataIterator`
- Merchant directory: `setup/merchant/model/MerchantDirectoryEntry`
- Merchant-specific data filters are applied in Mongo and Dremio provider utilities before fetching report data.

### 6.3 Report Generation

- Generator facade: `generation/writer/ReportFileGenerator`
- Writer strategies:
  - CSV report writer/generator
  - XLSX report writer/generator
  - PDF report writer/generator
- Large XLSX reports can be split into chunked files.
- XLSX/PDF reports can fall back to CSV when configured row limits are exceeded.

### 6.4 Delivery

- Delivery orchestrator: `generation/delivery/ReportDeliveryService`
- S3 storage: `generation/storage/s3/S3ServiceImpl`
- SFTP dispatch: SFTP delivery services
- Communication notifier: `notification/ReportCommunicationNotifier`
- S3 uploads are protected by an upload bulkhead (`s3.upload.max-concurrent`) to avoid exhausting the AWS SDK connection pool.

### 6.5 Configuration and Validation

- System config service: `serviceImpl/SystemConfigurationServiceImpl`
- Reports config service: `serviceImpl/ReportsConfigurationServiceImpl`
- Template config service: `serviceImpl/TemplateConfigServiceImpl`
- Specification framework: `validation/spec/*`

### 6.6 Search feed, Stats, and Archival

- Search: none of its own; records are published to Rider_SearchAPI (the only search owner) through its Redis stream
- Stats and dashboard: `stats/*`, `dashboard/*`
- Archival retrieval/correction: `archival/*`

## 7. End-to-End Flows

### 7.1 Scheduled Job
1. Job is dispatched by scheduler/dispatcher.
2. Scheduled use-case marks metadata in-progress.
3. Pipeline validates cron/spec/config and fetches data.
4. Format writer generates output file.
5. Delivery service dispatches configured channels.
6. Metadata state transitions to success/failure.
7. Lifecycle events are published to listeners.

### 7.2 Manual Trigger
1. API request enters manual use-case service.
2. Command runner executes numbered steps.
3. Preparation/dispatch/outcome services coordinate generation + delivery.
4. For product-level reports, the generated file/response is returned.
5. For merchant-level reports, durable batch/job records are created and the API returns `202 Accepted` with a `batchId`.

### 7.3 Merchant Report Batch
1. Manual trigger identifies `ReportSpec.merchantSpecific=true`.
2. `MerchantReportJobService` creates a `merchant_report_batches` document.
3. For `SPECIFIC` merchant selection, one `merchant_report_jobs` document is inserted per supplied merchant ID.
4. For `ALL` merchant selection, `MerchantReportBatchBuilderWorker` pages merchants from `merchant_directory` and inserts merchant jobs incrementally.
5. `MerchantReportJobWorker` atomically claims queued merchant jobs.
6. Each merchant job executes the normal manual report pipeline with exactly one merchant ID.
7. Job status is marked `SUCCESS` or `FAILED`; completed records receive TTL expiry.

### 7.4 Async Report Job
1. API creates a `ReportsMetadata` record with `processingStatus=QUEUED`.
2. `ReportQueuedJobWorker` claims queued metadata jobs.
3. Same-report and format-specific concurrency limits are enforced.
4. Claimed jobs execute through `ReportExecutionPipeline`.
5. Status, cancel, requeue, and download operations use job metadata.

## 8. Data Models (Operational)

Primary entities:
- `ReportSpec`: report definition and schedule.
- `SystemConfiguration`: data/storage/mail/security settings per product.
- `ReportsMetadata`: execution status, timings, volume, failure, retryability.
- `ReportExecutionStep`: stage-level tracking data.
- `MerchantDirectoryEntry`: flat merchant lookup for scalable merchant paging.
- `MerchantReportBatch`: durable merchant report request and batch cursor state.
- `MerchantReportJob`: durable per-merchant execution work item.

## 9. API Surface

Primary base path: `/api/v1/reports`  
Helper path: `/api/helper`

Key groups:
- Report trigger, preview, download
- Async jobs (create/status/cancel/download)
- System configuration CRUD + validations
- Reports configuration CRUD + rollback
- Template and custom field configuration
- Stats and dashboard endpoints

Detailed endpoint reference:
- `API.md`

## 10. Configuration and Environment

Main configuration files:
- `src/main/resources/application.properties`
- `src/main/resources/application-dev.properties`
- `src/main/resources/application-qa.properties`
- `src/main/resources/application-uat.properties`
- `src/main/resources/application-proserv.properties`

Important property groups:
- datasource (`spring.data.mongodb.*`, `reporthub.datasources.dremio.*`)
- delivery providers (S3/SFTP/SMTP/Mailgun)
- report executors and queue workers (`report.scheduler.*`, `report.queue.worker.*`, `report.merchant.*`)
- S3 upload bulkhead (`s3.upload.max-concurrent`)
- resilience (`resilience4j.*`)
- observability (`management.*`)
- rate limiting (`app.rate-limit.*`)
- domain event webhook (`reports.domain-events.webhook.*`)

## 11. Build, Run, and Test

Build:
```powershell
.\gradlew.bat clean build
```

Run:
```powershell
.\gradlew.bat bootRun
```

Targeted architecture guardrails:
```powershell
.\gradlew.bat test --tests com.railcab.reports.ArchitectureRulesTest
```

## 12. Observability and Operations

Operational features:
- Actuator health and metrics endpoints
- Prometheus metrics exposure
- lifecycle event metrics in `ReportsMetrics`
- execution stage tracking through `ReportExecutionTracker`
- durable job status in `ReportsMetadata`
- merchant batch/job progress in `merchant_report_batches` and `merchant_report_jobs`
- notifications and optional webhooks for lifecycle side effects

Runbook references:
- `docs/runbooks/deployment.md`
- `docs/runbooks/incident-response.md`
- `docs/runbooks/rollback.md`

## 13. Failure Handling Model

Failures are normalized through `ReportFailureResolutionChain`, producing:
- user-facing message
- user-facing code
- retryable flag

This output is used consistently by pipeline and metadata layers for:
- error response semantics
- retry eligibility
- operational notifications

Merchant report failure handling:
- A failed merchant job is isolated to that merchant.
- Other merchant jobs in the same batch continue processing.
- Stale `IN_PROGRESS` merchant jobs are requeued by timeout.
- Successful and failed merchant queue records are removed after retention through TTL and cleanup worker fallback.

## 14. Security Considerations

- JWT-based request security (environment-configurable)
- centralized security-context utility for actor resolution
- AES-based sensitive configuration handling
- TLS and credential-based provider integration support
- architecture tests enforce secure usage patterns and boundaries

## 15. Developer Checklist

Before adding a new provider/format/use-case:
1. Add/extend service contract in `service/*`.
2. Keep controller thin; implement behavior in `serviceImpl/*`.
3. Use existing strategy/registry/state/specification hooks.
4. Add/extend failure resolver if new failure class appears.
5. Publish domain events for side effects instead of direct coupling.
6. For merchant-specific reports, confirm Mongo/Dremio data retrieval receives and applies merchant ID filters.
7. Confirm output file names are unique for product, merchant, batch, and format.
8. Add tests and ensure `ArchitectureRulesTest` passes.
9. Update:
   - `docs/architecture/HLD.md`
   - `docs/architecture/LLD.md`
   - `docs/architecture/report-generation-flow.md`
   - `API.md` (if endpoint changes)
   - `docs/engineering/design-pattern-catalog.md`

## 16. Related Documentation

- `docs/architecture/HLD.md`
- `docs/architecture/LLD.md`
- `docs/architecture/report-generation-flow.md`
- `API.md`
- `docs/engineering/design-pattern-catalog.md`
- `docs/engineering/solid-design-refactor.md`
- `docs/engineering/observability-dashboard-mapping.md`
