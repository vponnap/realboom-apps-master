# Report Hub HLD

Date: 2026-06-04  
Project: `Rider_ReportService`

## 1. Objective

Report Hub provides product-level and merchant-level report generation for manual, scheduled, and async job execution. It supports data retrieval from MongoDB and Dremio, generates CSV/XLSX/PDF output, delivers files through configured channels, and persists execution metadata for audit and operations.

The current design supports:
- Immediate manual product reports.
- Manual merchant reports queued per merchant.
- Scheduled product reports from report configuration cron/schedule rules.
- Async report jobs with job ID, status, cancel, requeue, and download operations.
- Controlled concurrency for Mongo/Dremio, report generation, and S3 uploads.

## 2. High-Level Architecture

```text
Clients / UI / Scheduler
        |
        v
ReportGenerationController
        |
        v
ReportGenerationOrchestrator
        |
        +--> ManualReportExecutionService
        |       |
        |       +--> Product report pipeline
        |       |
        |       +--> MerchantReportJobService
        |               |
        |               v
        |        merchant_report_batches / merchant_report_jobs
        |               |
        |               +--> MerchantReportBatchBuilderWorker
        |               +--> MerchantReportJobWorker
        |
        +--> ReportScheduler
        |       |
        |       v
        |  ReportExecutionPipeline
        |
        +--> ReportJobServiceImpl
                |
                v
          ReportsMetadata QUEUED job
                |
                v
          ReportQueuedJobWorker
                |
                v
          ReportExecutionPipeline

Shared lower layers:
  ReportConfigService
  ReportDataService -> MongoClientProvider / DremioClientProvider
  ReportFileGenerator -> CSV / XLSX / PDF
  ReportDeliveryService -> S3 / SFTP / Email
  ReportMetadataService / ReportsMetadataStateMachine
```

## 3. Runtime Components

| Component | Responsibility |
| --- | --- |
| `ReportGenerationController` | Exposes manual trigger, async job, scheduled trigger, download, status, cancel, requeue, and search endpoints. |
| `ReportGenerationOrchestrator` | Coordinates use-case services and hides implementation details from the controller. |
| `ManualReportExecutionService` | Owns manual report validation, execution-mode resolution, product report execution, and merchant queue submission. |
| `ReportScheduler` | Reads report configurations and dispatches scheduled reports when cron/schedule rules match. |
| `ReportExecutionPipeline` | Runs scheduled and async job reports end to end. |
| `ReportJobServiceImpl` | Creates and manages async report jobs using `ReportsMetadata`. |
| `ReportQueuedJobWorker` | Claims queued async jobs and executes them through the orchestrator. |
| `MerchantReportJobService` | Creates merchant report batches and merchant job records. |
| `MerchantReportBatchBuilderWorker` | Builds merchant jobs page by page for `ALL` merchant selection. |
| `MerchantReportJobWorker` | Claims merchant jobs and runs one merchant report at a time according to configured concurrency. |
| `MongoClientProvider`, `DremioClientProvider` | Data-provider entry points for count validation, count retrieval, and data fetch. |
| `S3ServiceImpl` | Uploads files to S3 with upload concurrency protection. |

## 4. Execution Entry Points

### 4.1 Manual Product Report

```text
POST /api/v1/reports/trigger-report
  -> ManualReportExecutionService
  -> validate request and access
  -> load ReportSpec and SystemConfiguration
  -> retrieve/validate row count
  -> fetch data
  -> generate file
  -> deliver file
  -> persist ReportsMetadata
```

This path is used when `ReportSpec.merchantSpecific=false`.

### 4.2 Manual Merchant Report

```text
POST /api/v1/reports/trigger-report
  -> ManualReportExecutionService
  -> ReportSpec.merchantSpecific=true
  -> MerchantReportJobService
  -> create MerchantReportBatch
  -> create MerchantReportJob records
  -> return 202 Accepted with batchId
```

Merchant execution then happens asynchronously:

```text
MerchantReportJobWorker
  -> claim QUEUED merchant job
  -> load batch request/spec
  -> execute one merchant report
  -> mark job SUCCESS or FAILED
```

This prevents HTTP requests from holding one thread for thousands or millions of merchants.

### 4.3 Scheduled Report

```text
@Scheduled controller trigger
  -> ReportScheduler
  -> load ReportsConfiguration
  -> evaluate schedule/cron
  -> ReportExecutionPipeline
```

Scheduled reports use `ReportExecutionMode.SCHEDULER`.

### 4.4 Async Report Job

```text
POST /api/v1/reports/jobs
  -> ReportJobServiceImpl
  -> create ReportsMetadata with processingStatus=QUEUED
  -> return jobId

ReportQueuedJobWorker
  -> claim QUEUED job
  -> execute job through ReportExecutionPipeline
```

## 5. Merchant Scale Design

Merchant reports are designed as durable work items rather than in-memory tasks.

Key design decisions:
- The API creates durable batch/job documents and returns immediately.
- `ALL` merchants are paged from `merchant_directory`; the service does not load all merchants into memory.
- Each merchant job is claimed atomically from MongoDB, so multiple pods can process safely.
- Output file names include merchant ID and batch ID.
- Mongo/Dremio data fetch requires merchant context for merchant-specific reports.
- S3 upload concurrency is protected separately from report worker concurrency.
- TTL removes completed queue records after retention.

## 6. Data Stores

| Store/collection | Purpose |
| --- | --- |
| `ReportsConfiguration` | Product report configuration and `ReportSpec` definitions. |
| `ReportsMetadata` | Execution metadata, async job state, file status, delivery status, audit details. |
| `merchant_directory` | Flat merchant lookup collection used for scalable merchant paging. |
| `merchant_report_batches` | One batch per manual merchant report request. |
| `merchant_report_jobs` | One job per merchant report execution. |
| Source MongoDB collections | Report source data when the data provider is Mongo. |
| Dremio datasets | Report source data when the data provider is Dremio. |
| S3/SFTP | Generated report artifact storage and delivery. |

## 7. Scalability Model

Scale with controlled concurrency, not unlimited parallelism.

Important controls:

```properties
report.queue.worker.max-active-jobs
report.queue.worker.max-active-csv-jobs
report.queue.worker.max-active-xlsx-jobs
report.queue.worker.max-active-pdf-jobs

report.merchant.worker.max-active-jobs
report.merchant.pool-size
report.merchant.enqueue-page-size

s3.upload.max-concurrent
```

Recommended production model:
- API pods handle requests and create durable work.
- Worker pods process queued reports.
- Autoscale worker pods based on queue depth, oldest queued job age, and active job count.
- Keep total concurrency within Mongo, Dremio, JVM, and S3 capacity.

## 8. Reliability and Recovery

Reliability mechanisms:
- Queued jobs are persisted before processing.
- Workers claim jobs atomically.
- Stale `IN_PROGRESS` jobs are requeued after timeout.
- Merchant job failures are isolated per merchant.
- Async job status can be queried and jobs can be requeued.
- Metadata state transitions are centralized through state-machine services.
- Completed merchant queue records use TTL and cleanup fallback.

## 9. Security and Access

Access is enforced before report execution:
- Manual flow checks report access scope before execution or queueing.
- Metadata search filters results by access scope.
- Downloads resolve metadata and product configuration before fetching artifacts.

## 10. Observability

Operational visibility comes from:
- `ReportsMetadata` processing/file/delivery state.
- Execution tracker steps.
- Job and trigger metrics.
- Worker logs for queued, claimed, completed, failed, and stale jobs.
- Queue collections for merchant batch/job progress.

## 11. Related Documents

- `docs/architecture/report-generation-flow.md`
- `docs/architecture/LLD.md`
- `docs/runbooks/operational-resilience.md`
- `docs/runbooks/incident-response.md`
