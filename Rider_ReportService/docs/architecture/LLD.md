# Report Hub LLD

Date: 2026-06-04  
Project: `Rider_ReportService`

## 1. Scope

This low-level design describes the current implementation of report generation in `Rider_ReportService`, including manual reports, scheduled reports, async jobs, product-level reports, merchant-level reports, durable queues, data retrieval, file generation, delivery, and cleanup.

## 2. Core Domain Objects

### 2.1 `ReportSpec`

`ReportSpec` defines how a report should execute.

Important fields:
- `reportCode`, `version`, `outputFileName`.
- `reportFormat`, `reportFormats`.
- `reportFrequency`, `manualFrequency`, `schedulerFrequency`, `customFrequency`.
- `manualFromDate`, `manualToDate`, `customFromDate`, `customToDate`, `schedules`.
- `filters`, `filtersRequired`.
- `merchantSpecific`, `merchantSelectionType`, `merchantIds`.
- `executionBatchId`.
- `fileStorageChannel`, email/SFTP/S3 delivery settings.

### 2.2 `ReportsMetadata`

`ReportsMetadata` stores execution state and audit information.

Important uses:
- Normal manual/scheduled report metadata.
- Async job queue state using `processingStatus=QUEUED`.
- File status, delivery status, failure code, retryability, timings, and execution context.

### 2.3 `MerchantReportBatch`

Collection: `merchant_report_batches`

Purpose:
- Stores one manual merchant report request.
- Holds original request and resolved `ReportSpec` so worker pods can execute later.

Important fields:
- `id`.
- `productName`, `reportName`, `reportCode`, `username`.
- `selectionType`.
- `request`, `reportSpec`.
- `status`.
- `createdAt`, `buildStartedAt`, `buildCompletedAt`.
- `buildCursor`, `buildCursorMerchantId`.
- `usingEmbeddedMerchantFallback`.
- `totalMerchants`, `queuedMerchants`.
- `failureReason`.
- `expiresAt`.

Indexes:
- `status + createdAt + _id`.
- `productName + reportCode + status`.
- TTL index on `expiresAt`.

### 2.4 `MerchantReportJob`

Collection: `merchant_report_jobs`

Purpose:
- Stores one merchant report execution.

Important fields:
- `id`.
- `batchId`.
- `productName`, `reportName`, `reportCode`.
- `merchantId`.
- `status`.
- `queuedAt`, `startedAt`, `completedAt`.
- `attemptCount`.
- `failureReason`.
- `expiresAt`.

Indexes:
- `status + queuedAt + _id` for atomic claiming.
- `batchId + status`.
- `productName + reportCode + status`.
- `productName + merchantId + status`.
- TTL index on `expiresAt`.

### 2.5 `MerchantDirectoryEntry`

Collection: `merchant_directory`

Purpose:
- Flat merchant lookup collection for scalable merchant paging.

Important fields:
- `productName`.
- `merchantId`.
- `mid`.
- `merchantName`.
- `status`.
- `updatedAt`.

Indexes:
- Unique/product lookup by `productName + mid`.
- Paging/status lookup by `productName + status + mid`.

## 3. Manual Product-Level Sequence

```text
ReportGenerationController.triggerReport(req)
  -> ReportGenerationOrchestrator.triggerReport(req)
  -> ManualReportExecutionService.triggerReport(req)
     -> create ReportExecutionTracker
     -> initialize ReportsMetadata as IN_PROGRESS
     -> convert requestObject to ReportSpec
     -> validate date ranges
     -> validate request
     -> load configured ReportSpec
     -> check ReportAccessScopeService
     -> resolve execution mode
     -> apply filters/date range/frequency/format
     -> executeFormatPipelines
        -> executePipeline
           -> load SystemConfiguration
           -> retrieve row count if required
           -> apply CSV fallback if XLSX/PDF limit exceeded
           -> validate row count if required
           -> fetch data from provider
           -> build file name
           -> create metadata
           -> generate file
           -> dispatch file
           -> finalize metadata
           -> return response/download
```

Execution mode resolution:
- `CUSTOM` when filters or custom date range are supplied.
- `MANUAL` otherwise.

## 4. Manual Merchant-Level Sequence

### 4.1 Request Handling

```text
ManualReportExecutionService.triggerReport
  -> load and validate ReportSpec
  -> spec.setMerchantSpecific(request.isMerchantSpecific())
  -> if spec.isMerchantSpecific()
       -> MerchantReportJobService
       -> return 202 Accepted
```

### 4.2 Specific Merchants

```text
MerchantReportJobService.enqueueSelectedMerchants
  -> createBatch(selectionType=SPECIFIC, status=IN_PROGRESS)
  -> insertJobs(batch, merchantIds)
  -> markBatchBuilt(status=SUCCESS)
  -> return MerchantReportQueueResult
```

Each merchant ID creates one `MerchantReportJob` with:

```text
status=QUEUED
queuedAt=now
attemptCount=0
```

### 4.3 All Merchants

```text
MerchantReportJobService.enqueueAllMerchants
  -> createBatch(selectionType=ALL, status=QUEUED)
  -> return MerchantReportQueueResult
```

Batch building runs outside the API thread:

```text
MerchantReportBatchBuilderWorker.buildNextBatchPage
  -> claimNextBatch(status=QUEUED, selectionType=ALL)
  -> buildOnePage
     -> buildOneDirectoryPage
        -> query merchant_directory by productName
        -> apply mid > buildCursorMerchantId
        -> sort by mid ASC
        -> limit report.merchant.enqueue-page-size
        -> insert MerchantReportJob records
        -> update cursor and counts
        -> if final page: status=SUCCESS, buildCompletedAt=now
        -> else: status=QUEUED
     -> fallback buildOneEmbeddedPage only if directory has no entries at start
```

The embedded merchant fallback reads `Merchant.merchantList` with Mongo `$slice`. It is for backward compatibility only.

### 4.4 Merchant Job Execution

```text
MerchantReportJobWorker.processQueuedMerchantJobs
  -> requeueStaleInProgressJobs
  -> while activeJobs < maxActiveJobs
       -> claimNextJob(status=QUEUED)
       -> submit runJob to merchantReportExecutor

runJob(job)
  -> load MerchantReportBatch by batchId
  -> ManualReportExecutionService.executeMerchantReportJob
     -> clone ReportSpec
     -> set merchantIds=[merchantId]
     -> set executionBatchId=batchId
     -> executeFormatPipelines
  -> markCompleted or markFailed
  -> expireBatchIfAllJobsDone
```

Claim operation:
- Uses `findAndModify` with `status=QUEUED`.
- Sets `status=IN_PROGRESS`, `startedAt=now`, increments `attemptCount`.

Failure behavior:
- A failed merchant job does not stop other merchant jobs in the batch.
- Failed jobs use longer retention than successful jobs.

## 5. Scheduled Report Sequence

```text
ReportGenerationController.scheduledReportTrigger
  -> ReportGenerationOrchestrator.triggerScheduledReportsAsync
  -> ReportScheduler.triggerScheduledReportsAsync
     -> now = Asia/Kolkata
     -> find all ReportsConfiguration
     -> for each ReportSpec
          -> skip if SCHEDULER mode not supported
          -> if schedules exist: evaluate schedule.shouldRunNow(now)
          -> else: evaluate spec.shouldRunNow(now)
          -> clone ReportSpec
          -> apply scheduler frequency
          -> submit ReportExecutionPipeline.executeReport
```

`ReportExecutionPipeline.executeReport`:

```text
expand multiple formats
  -> check active flag
  -> cron check when required
  -> build file name
  -> create/load metadata
  -> mark metadata IN_PROGRESS
  -> load SystemConfiguration
  -> acquire ReportExecutionLimiter permit
  -> retrieve row count for XLSX/PDF
  -> apply format fallback
  -> validate row count
  -> fetch data
  -> generate report
  -> dispatch report
  -> persist execution metadata
  -> mark spec execution success/failure
  -> release limiter permit
```

## 6. Async Job Sequence

### 6.1 Job Creation

```text
ReportGenerationController.createReportJob
  -> ReportJobServiceImpl.enqueueReportJob
     -> validate productName and requestObject
     -> convert requestObject to ReportSpec
     -> resolve configured ReportSpec by reportCode/version or outputFileName
     -> create ReportsMetadata
        processingStatus=QUEUED
        fileStatus=NOT_STARTED
        deliveryStatus=PENDING
        queuedAt=now
        attemptCount=0
        retryable=true
     -> return jobId
```

### 6.2 Job Worker

```text
ReportQueuedJobWorker.processNextQueuedJob
  -> requeueStaleInProgressJobs
  -> claimNextQueuedJob
     -> scan QUEUED ReportsMetadata
     -> skip if same product/report already IN_PROGRESS
     -> skip if format-specific active limit reached
     -> claim by id using findAndModify
  -> reportGenerationOrchestrator.executeJob(metadataId)
```

Job APIs:
- Status returns processing/file/delivery status and timestamps.
- Cancel marks cancellation requested.
- Requeue marks queued and clears failure/timing fields.
- Download resolves metadata and delegates to report download.

## 7. Data Retrieval Design

Data provider routing happens through provider-specific client providers.

Mongo:

```text
MongoClientProvider
  -> MongoUtil.retrieveCount / validateCount / fetchData
  -> Mongo cursor or aggregation pipeline
```

Dremio:

```text
DremioClientProvider
  -> DremioUtil.retrieveCount / validateCount / fetchData
  -> SQL query through Dremio client
```

Merchant-specific safeguards:
- `merchantSpecific=true` requires a merchant ID during data retrieval.
- Mongo applies merchant filter conditions.
- Dremio applies merchant condition to the query.
- Missing merchant ID fails fast.

This prevents a merchant job from accidentally fetching product-wide data.

## 8. File Generation and Delivery

File generation:

```text
UnifiedDataIterator
  -> ReportFileGenerator
  -> CSV/XLSX/PDF implementation
  -> local/staged file path
```

Delivery:

```text
ReportDeliveryService
  -> sendToCommunicationChannelSync
  -> S3 / SFTP / Email / configured channel
  -> DeliveryResult
  -> metadata update
```

Merchant file naming:

```text
<base-report-name>_<merchantId>_<batchId>.<extension>
```

This makes output safe when multiple worker pods generate the same report configuration for different merchants.

## 9. Concurrency Design

Executors are configured in `AsyncConfig`.

| Executor/worker | Purpose |
| --- | --- |
| `reportSchedulerExecutor` | Lightweight scheduled/job orchestration. |
| `mongoExecutor` | Mongo/Dremio data fetch and count operations. |
| `reportsGenerationExecutor` | File generation work. |
| `reportsDispatchExecutor` | Delivery/dispatch work. |
| `merchantReportExecutor` | Merchant job orchestration. |
| `ReportQueuedJobWorker` | Controls async metadata job active count. |
| `MerchantReportJobWorker` | Controls merchant job active count. |

Important properties:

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

The queue capacity is only the in-memory executor queue. Durable merchant jobs are stored in MongoDB, so jobs are not lost when the executor queue is full.

## 10. TTL and Cleanup Design

Merchant queue documents use `expiresAt` with Mongo TTL indexes.

TTL rules:
- `QUEUED` and `IN_PROGRESS` jobs do not have `expiresAt`.
- `SUCCESS` jobs get `expiresAt` using completed retention.
- `FAILED` jobs get `expiresAt` using failed retention.
- Batches expire only after build completion and after no active jobs remain.
- Retention value `0` or negative disables expiry for that path.

Cleanup properties:

```properties
report.merchant.queue-cleanup.completed-retention-days=7
report.merchant.queue-cleanup.failed-retention-days=30
report.merchant.queue-cleanup.fixed-delay-ms=3600000
```

`MerchantReportQueueCleanupWorker` remains as an application-level fallback in addition to Mongo TTL.

## 11. Multi-Pod Safety

The design is safe for multiple pods because:
- Queue jobs are claimed atomically with `findAndModify`.
- Merchant batch paging stores cursor state in MongoDB.
- Each merchant output file includes merchant ID and batch ID.
- S3 upload concurrency is bounded per pod.
- Stale `IN_PROGRESS` jobs can be requeued after timeout.

Operational requirement:
- Total concurrency equals per-pod concurrency multiplied by pod count.
- Scale worker pods carefully against Mongo, Dremio, S3, and JVM capacity.

## 12. Error Handling

| Area | Behavior |
| --- | --- |
| Manual product report | Global failures are handled by `ManualExecutionOutcomeService`. |
| Scheduled report | `ReportExecutionPipeline` marks metadata failed and sends failure notification. |
| Async job | Worker logs failure; status remains in metadata and can be requeued. |
| Merchant job | Job is marked `FAILED`; other merchants continue. |
| Data source failure | Metadata is marked failed/retryable where appropriate. |
| Delivery failure | Metadata is marked failed with delivery error code. |

## 13. Operational Queries

Useful checks:

```text
merchant_report_batches by id/status
merchant_report_jobs by batchId/status
ReportsMetadata by processingStatus/fileStatus/deliveryStatus
oldest queued job age
active IN_PROGRESS job count
failed job count by failureReason
```

## 14. Future Enhancements

Recommended next steps for very high volume:
- Split API and worker deployments.
- Scale workers using queue metrics through HPA/KEDA.
- Add max retry count and delayed retry for merchant jobs.
- Add dead-letter status for permanently failed merchant jobs.
- Consider Kafka/SQS/RabbitMQ for extreme queue volume while keeping MongoDB for metadata and audit.
