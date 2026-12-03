# Report Generation Flow

Date: 2026-06-04  
Project: `Rider_ReportService`

## Purpose

This document explains how reports are generated in `Rider_ReportService` so new engineers can understand the manual, scheduled, async job, product-level, and merchant-level flows.

The service has multiple entry points, but they all follow the same core lifecycle:

```text
Validate request/config
  -> Load report/system configuration
  -> Resolve execution mode, date range, frequency, format
  -> Retrieve row count when required
  -> Fetch report data from Mongo or Dremio
  -> Generate CSV/XLSX/PDF output
  -> Upload/store/deliver file
  -> Persist metadata and execution tracking
```

## Main Code Areas

| Area | Main classes |
| --- | --- |
| REST entry points | `ReportGenerationController` |
| Manual execution | `ManualReportExecutionService` |
| Manual preparation | `ManualReportPreparationService` |
| Manual dispatch/output | `ManualReportDispatchService` |
| Scheduled execution | `ReportScheduler`, `ReportExecutionPipeline` |
| Async report jobs | `ReportJobServiceImpl`, `ReportQueuedJobWorker` |
| Merchant report queue | `MerchantReportJobService`, `MerchantReportBatchBuilderWorker`, `MerchantReportJobWorker` |
| Metadata | `ReportsMetadata`, `ReportMetadataService`, `ReportsMetadataStateMachine` |
| Data providers | `MongoClientProvider`, `MongoUtil`, `DremioClientProvider`, `DremioUtil` |
| File generation | `ReportFileGenerator`, CSV/XLSX/PDF generators |
| Storage/delivery | `ReportDeliveryService`, `S3ServiceImpl`, SFTP/email delivery services |
| Executors | `AsyncConfig` |

## Report Types

### Product-Level Report

A product-level report is generated once for the product and report configuration. It does not split work by merchant.

Typical examples:
- Product settlement summary.
- Operational report for all product data.
- Admin report where merchant-specific filtering is not enabled.

Important behavior:
- `ReportSpec.merchantSpecific` is `false`.
- Manual flow executes immediately in `ManualReportExecutionService`.
- Scheduled flow executes through `ReportScheduler` and `ReportExecutionPipeline`.
- File name is based on product/report/date/format.

### Merchant-Level Report

A merchant-level report generates one independent report per merchant. This is used when the same report configuration must be produced separately for many merchants.

Important behavior:
- `ReportSpec.merchantSpecific` is `true`.
- `merchantSelectionType` controls scope:
  - `SPECIFIC`: only the supplied merchant IDs are queued.
  - `ALL`: merchants are paged from `merchant_directory` and queued in batches.
- Each merchant execution receives one merchant ID.
- Mongo/Dremio data retrieval applies a merchant filter.
- Output file names include merchant ID and batch ID so multiple pods do not overwrite each other.

## Manual Report Flow

Endpoint:

```text
POST /api/v1/reports/trigger-report
```

High-level flow:

```text
ReportGenerationController.triggerReport
  -> ReportGenerationOrchestrator.triggerReport
  -> ManualReportExecutionService.triggerReport
  -> validate request date ranges
  -> load configured ReportSpec
  -> check report access scope
  -> resolve execution mode: MANUAL or CUSTOM
  -> apply date range, frequency, filters, format
  -> if merchantSpecific=false: executeFormatPipelines
  -> if merchantSpecific=true: enqueue merchant work
```

Product-level manual execution:

```text
ManualReportExecutionService.executePipeline
  -> load SystemConfiguration
  -> retrieve row count when required
  -> fallback XLSX/PDF to CSV if row limit is exceeded
  -> validate row count when required
  -> fetch data from Mongo/Dremio
  -> build file name
  -> create ReportsMetadata
  -> generate report file
  -> dispatch file to configured channel
  -> finalize metadata and tracking
  -> return generated file/response
```

Multiple formats:
- If `ReportSpec.reportFormats` contains more than one format, each format is cloned into a separate `ReportSpec`.
- Each format runs through the same pipeline.

Large XLSX:
- If XLSX row count exceeds the configured XLSX chunk limit, the service generates chunked XLSX files.
- Each chunk gets its own metadata record.

## Manual Merchant Report Flow

Manual merchant reports do not execute every merchant inside the HTTP request. The request creates durable queue records and returns `202 Accepted`.

Entry flow:

```text
ManualReportExecutionService.triggerReport
  -> load/validate ReportSpec
  -> spec.isMerchantSpecific() == true
  -> MerchantReportJobService.enqueueSelectedMerchants OR enqueueAllMerchants
  -> return batchId, batchStatus, totalMerchants, queuedMerchants
```

### Specific Merchant Selection

```text
MerchantReportJobService.enqueueSelectedMerchants
  -> create MerchantReportBatch
  -> insert one MerchantReportJob per merchant ID
  -> mark batch build as SUCCESS
  -> jobs remain QUEUED until MerchantReportJobWorker claims them
```

### All Merchant Selection

`ALL` does not load all merchants into memory. It creates a batch and lets the batch builder page merchants over time.

```text
MerchantReportJobService.enqueueAllMerchants
  -> create MerchantReportBatch with status QUEUED
  -> return 202 Accepted

MerchantReportBatchBuilderWorker
  -> claims one QUEUED ALL batch
  -> reads merchant_directory by productName and mid cursor
  -> inserts MerchantReportJob records page by page
  -> updates cursor and queued counts
  -> marks batch SUCCESS after all merchants are queued
```

The preferred merchant source is the flat `merchant_directory` collection:

```text
merchant_directory
  productName
  merchantId
  mid
  merchantName
  status
  updatedAt
```

The embedded `Merchant.merchantList` flow exists only as a fallback for older data.

### Merchant Job Processing

```text
MerchantReportJobWorker
  -> requeue stale IN_PROGRESS jobs
  -> atomically claim QUEUED MerchantReportJob
  -> load MerchantReportBatch
  -> call ManualReportExecutionService.executeMerchantReportJob
  -> clone ReportSpec
  -> set merchantIds = [merchantId]
  -> set executionBatchId = batchId
  -> execute normal manual pipeline
  -> mark job SUCCESS or FAILED
```

Concurrency is controlled by:

```text
report.merchant.worker.max-active-jobs
report.merchant.pool-size
report.merchant.queue-capacity
```

For "2 reports at a time", set worker and pool values consistently:

```properties
report.merchant.worker.max-active-jobs=2
report.merchant.pool-size=2
```

## Scheduled Report Flow

The scheduled trigger runs from `ReportGenerationController.scheduledReportTrigger`.

```text
@Scheduled every minute
  -> ReportGenerationOrchestrator.triggerScheduledReportsAsync
  -> ReportScheduler.triggerScheduledReportsAsync
  -> load all ReportsConfiguration documents
  -> iterate ReportSpec entries
  -> skip specs that do not support SCHEDULER mode
  -> evaluate schedules or cron expression
  -> submit matching specs to reportSchedulerExecutor
  -> ReportExecutionPipeline.executeReport
```

Scheduled pipeline:

```text
ReportExecutionPipeline.executeReport
  -> expand multiple formats
  -> check active flag and cron
  -> create/load ReportsMetadata
  -> load SystemConfiguration
  -> acquire execution limiter permit
  -> retrieve/validate row count when required
  -> fetch data from Mongo/Dremio
  -> generate file
  -> dispatch file
  -> persist metadata and update spec execution stats
  -> release limiter permit
```

Scheduled reports use `ReportExecutionMode.SCHEDULER`. If `schedulerFrequency` is configured, it overrides the general `reportFrequency` for that run.

## Async Job Flow

Async report jobs are used when the API should return immediately and the caller will poll status/download later.

Endpoints:

```text
POST /api/v1/reports/jobs
POST /api/v1/reports/trigger-report-async
GET  /api/v1/reports/jobs/{jobId}/download
```

Creation flow:

```text
ReportGenerationController.createReportJob
  -> ReportJobServiceImpl.enqueueReportJob
  -> resolve configured ReportSpec
  -> create ReportsMetadata with processingStatus=QUEUED
  -> return jobId and status=QUEUED
```

Worker flow:

```text
ReportQueuedJobWorker
  -> requeue stale IN_PROGRESS metadata jobs
  -> scan QUEUED ReportsMetadata
  -> skip same product/report if already running
  -> enforce format-specific active limits
  -> atomically claim job as IN_PROGRESS
  -> ReportGenerationOrchestrator.executeJob(jobId)
  -> scheduled pipeline executes the report
```

Async job status is stored on `ReportsMetadata`.

## Data Retrieval

The data provider is selected from product/system/report configuration.

Mongo path:

```text
MongoClientProvider
  -> MongoUtil
  -> count validation/count retrieval/data cursor
```

Dremio path:

```text
DremioClientProvider
  -> DremioUtil
  -> count validation/count retrieval/data query
```

Merchant-specific data retrieval:
- Merchant jobs always pass one merchant ID to the data layer.
- Mongo adds a merchant filter across supported merchant fields.
- Dremio adds a merchant condition to the generated query.
- If a report is merchant-specific but no merchant ID is available, the data layer fails fast.

This prevents accidental product-wide data extraction inside a merchant report.

## File Naming and Storage

Product-level output:

```text
<base-report-name>.<extension>
```

Merchant-level output:

```text
<base-report-name>_<merchantId>_<batchId>.<extension>
```

The merchant ID and batch ID are required for safe multi-pod execution. Without them, two pods processing the same report configuration for different merchants could write to the same S3 key.

S3 upload concurrency is guarded in `S3ServiceImpl` by:

```properties
s3.upload.max-concurrent=50
```

This protects the AWS SDK connection pool and avoids letting report concurrency overload S3 uploads.

## Queue Collections

### `merchant_report_batches`

One document per merchant report request.

Important fields:
- `id`: batch ID returned to API callers.
- `productName`, `reportName`, `reportCode`.
- `request`: original `CommonRequestObject`.
- `reportSpec`: resolved report spec used by workers.
- `selectionType`: `ALL` or `SPECIFIC`.
- `status`: batch build status.
- `buildCursor`, `buildCursorMerchantId`: paging state.
- `totalMerchants`, `queuedMerchants`.
- `expiresAt`: TTL timestamp after work is complete.

### `merchant_report_jobs`

One document per merchant execution.

Important fields:
- `batchId`: links to `merchant_report_batches`.
- `merchantId`: merchant for this report.
- `status`: `QUEUED`, `IN_PROGRESS`, `SUCCESS`, `FAILED`.
- `queuedAt`, `startedAt`, `completedAt`.
- `attemptCount`.
- `failureReason`.
- `expiresAt`: TTL timestamp after terminal state.

## TTL and Cleanup

Completed merchant queue records are cleaned in two ways:

1. Mongo TTL index on `expiresAt`.
2. `MerchantReportQueueCleanupWorker` as an application-level fallback.

Retention properties:

```properties
report.merchant.queue-cleanup.completed-retention-days=7
report.merchant.queue-cleanup.failed-retention-days=30
report.merchant.queue-cleanup.fixed-delay-ms=3600000
```

Rules:
- `QUEUED` and `IN_PROGRESS` jobs do not have `expiresAt`.
- `SUCCESS` jobs use completed retention.
- `FAILED` jobs use failed retention.
- Batches expire only after the batch is built and no active jobs remain.
- If retention is `0` or negative, expiry is disabled for that path.

Mongo TTL deletion is asynchronous. Documents are deleted after the TTL monitor notices that `expiresAt` has passed.

## Concurrency and Scaling

Important executor/worker properties:

```properties
report.scheduler.pool-size=2
report.scheduler.queue-capacity=1000

report.queue.worker.max-active-jobs=2
report.queue.worker.max-active-csv-jobs=2
report.queue.worker.max-active-xlsx-jobs=1
report.queue.worker.max-active-pdf-jobs=1

report.merchant.worker.max-active-jobs=2
report.merchant.pool-size=2
report.merchant.queue-capacity=1000
report.merchant.enqueue-page-size=1000

s3.upload.max-concurrent=50
```

Scaling guidance:
- Scale worker pods by queued job count and oldest queued age, not only CPU/memory.
- Keep per-pod concurrency low enough to protect Mongo, Dremio, JVM heap, and S3.
- Total active merchant reports equals `pod count * report.merchant.worker.max-active-jobs`.
- Use the flat `merchant_directory` collection for large merchant counts.
- Avoid loading all merchants into application memory.

## Failure and Retry Behavior

Manual product-level failures:
- The manual service catches failures and persists failed metadata through `ManualExecutionOutcomeService`.

Scheduled failures:
- `ReportExecutionPipeline` marks metadata failed, resolves failure type, sends failure notification, and updates execution stats.

Async job failures:
- `ReportQueuedJobWorker` can requeue stale `IN_PROGRESS` metadata jobs.
- Job status can be checked, cancelled, requeued, or downloaded using job endpoints.

Merchant job failures:
- `MerchantReportJobWorker` marks the merchant job `FAILED`.
- Other merchant jobs in the same batch continue independently.
- Failed job documents remain longer than successful jobs based on retention settings.

## Adding a New Report

When adding or changing a report configuration, verify:

1. `ReportSpec` has the correct `reportCode`, `version`, `outputFileName`, formats, and execution modes.
2. Manual/scheduler/custom date ranges and frequencies are configured correctly.
3. Data source query supports row count and data retrieval.
4. Merchant-specific reports include a valid merchant filter path in Mongo/Dremio.
5. XLSX/PDF limits are configured so very large outputs fall back to CSV or chunked XLSX.
6. Delivery channel is configured in `SystemConfiguration`.
7. The output file name will be unique for the execution type.

## Operational Checks

For production troubleshooting, check these first:

| Symptom | Check |
| --- | --- |
| Manual request returns 202 but no merchant files appear | `merchant_report_batches`, `merchant_report_jobs`, `MerchantReportBatchBuilderWorker`, `MerchantReportJobWorker` logs |
| Jobs remain QUEUED | worker enabled flags, worker pod count, executor capacity, queue claim indexes |
| Jobs stuck IN_PROGRESS | stale timeout, pod restarts, datasource/S3 timeouts |
| S3 connection pool failures | `s3.upload.max-concurrent`, AWS SDK connection pool size, report concurrency |
| Mongo/Dremio overload | worker max-active settings, query indexes, row count queries |
| Duplicate or overwritten files | merchant file naming includes merchant ID and batch ID |
| TTL not deleting old queue docs | Mongo TTL index exists on `expiresAt`, auto-index creation setting, TTL monitor delay |

## Recommended Future Architecture

For very high volume merchant reports, split the runtime roles:

```text
API pods
  -> accept requests
  -> create batch/job records
  -> return 202

Worker pods
  -> build merchant job batches
  -> claim queued jobs
  -> generate reports
  -> upload/deliver files
```

Use HPA/KEDA-style autoscaling from queue metrics:
- queued job count
- oldest queued job age
- active job count
- datasource/S3 error rate

For extreme queue volume, consider replacing Mongo polling with Kafka, SQS, or RabbitMQ while keeping Mongo as the metadata/audit store.
