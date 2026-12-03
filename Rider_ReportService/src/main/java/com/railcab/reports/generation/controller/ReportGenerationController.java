package com.railcab.reports.generation.controller;

import com.railcab.reports.archival.dto.ArchivalSearchRequest;
import com.railcab.reports.archival.dto.ArchivalSearchResponse;
import com.railcab.reports.archival.service.ArchivalSearchService;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.observability.ReportsMetrics;
import com.railcab.reports.generation.etl.EtlReportTriggerRequest;
import com.railcab.reports.generation.etl.EtlReportTriggerService;
import com.railcab.reports.generation.orchestration.ReportGenerationOrchestrator;
import com.railcab.reports.execution.ReportAccessScopeService;
import com.railcab.reports.generation.job.ReportJobCommandService;
import com.railcab.reports.generation.job.ReportJobQueryService;
import com.railcab.reports.util.web.ApiResponseHelper;
import com.railcab.reports.util.web.RequestMapperUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller responsible for handling report generation, downloading,
 * previewing, and scheduled report triggers within the Reports module.
 * <p>
 * This controller supports:
 * </p>
 * <ul>
 * <li>Scheduled auto-generation of reports (CRON)</li>
 * <li>Manual report generation</li>
 * <li>Preview generation without saving metadata</li>
 * <li>Downloading previously generated reports from S3 or SFTP</li>
 * <li>Async dispatching of report delivery (email / SFTP / cloud)</li>
 * </ul>
 * <p>
 * Multiple storage providers are supported such as CLOUD (AWS S3) and SFTP,
 * dynamically chosen based on system configuration for each product.
 * </p>
 *
 * @author RealBoom
 */
@RestController
@RequestMapping(ReportsConstants.API_REPORTS_V1)
@Slf4j
public class ReportGenerationController {

	private final ReportGenerationOrchestrator reportGenerationOrchestrator;
	private final ArchivalSearchService archivalSearchService;
	private final ReportsMetrics reportsMetrics;
	private final ReportJobQueryService reportJobQueryService;
	private final ReportJobCommandService reportJobCommandService;
	private final ReportAccessScopeService reportAccessScopeService;
	private final EtlReportTriggerService etlReportTriggerService;

	public ReportGenerationController(@Lazy ReportGenerationOrchestrator reportGenerationOrchestrator,
			ArchivalSearchService archivalSearchService,
			ReportsMetrics reportsMetrics,
			ReportJobQueryService reportJobQueryService, ReportJobCommandService reportJobCommandService,
			ReportAccessScopeService reportAccessScopeService, EtlReportTriggerService etlReportTriggerService) {
		this.reportGenerationOrchestrator = reportGenerationOrchestrator;
		this.archivalSearchService = archivalSearchService;
		this.reportsMetrics = reportsMetrics;
		this.reportJobQueryService = reportJobQueryService;
		this.reportJobCommandService = reportJobCommandService;
		this.reportAccessScopeService = reportAccessScopeService;
		this.etlReportTriggerService = etlReportTriggerService;
	}

	/**
	 * Scheduled job that triggers report generation for reports configured with
	 * CRON-based scheduling.
	 * <p>
	 * Runs every 15 minutes (Asia/Kolkata timezone). Delegates to {@link #()} which
	 * performs asynchronous, fire-and-forget execution to avoid blocking scheduler
	 * threads.
	 * </p>
	 */
	@Scheduled(cron = ReportsConstants.CRON_EVERY_MINUTE, zone = ReportsConstants.ZONE_ASIA_KOLKATA)
	public void scheduledReportTrigger() {
		reportGenerationOrchestrator.triggerScheduledReportsAsync();
	}

	/**
	 * Downloads a previously generated report from its configured storage provider
	 * (Cloud/S3 or SFTP) based on metadata shared in the request.
	 *
	 * <p>
	 * This method performs the following steps:
	 * </p>
	 * <ol>
	 * <li>Extract report metadata such as file name, path, delivery channel</li>
	 * <li>Fetch system configuration for the associated product</li>
	 * <li>Validate storage provider and fetch file accordingly</li>
	 * <li>Return file as a downloadable attachment</li>
	 * </ol>
	 *
	 * @param reqobj wrapper containing report metadata (productName, channel,
	 *               fileName, filePath)
	 * @return downloadable file stream or structured error message
	 */
	@PostMapping(ReportsConstants.PATH_DOWNLOAD_REPORT)
	public ResponseEntity<?> downloadReport(@RequestBody CommonRequestObject reqobj) {
		log.info(ReportsConstants.LOG_DOWNLOAD_REPORT_REQUEST, reqobj);
		return reportGenerationOrchestrator.downloadReport(reqobj);
	}

	/**
	 * Returns a preview of a generated report stored in S3.
	 * <p>
	 * For PDF reports: returns the file bytes with {@code Content-Disposition: inline}
	 * so the browser renders it directly. For XLSX and CSV reports: returns a JSON
	 * table with headers and the first {@value com.railcab.reports.constants.ReportsConstants#PREVIEW_MAX_ROWS}
	 * data rows, along with the total row count.
	 * </p>
	 *
	 * @param reqobj wrapper containing ReportsMetadata (productName, filePath, reportFormat, fileName)
	 * @return inline PDF bytes or structured table preview, or error response
	 */
	@PostMapping(ReportsConstants.PATH_PREVIEW_S3_REPORT)
	public ResponseEntity<?> previewS3Report(@RequestBody CommonRequestObject reqobj) {
		log.info("S3 report preview requested | product={}", reqobj.getProductName());
		return reportGenerationOrchestrator.previewS3Report(reqobj);
	}

	/**
	 * Manually triggers report generation for a selected report definition. This
	 * endpoint:
	 * <ul>
	 * <li>Validates request payload</li>
	 * <li>Fetches MongoDB data asynchronously</li>
	 * <li>Generates the report bytes asynchronously</li>
	 * <li>Saves metadata in MongoDB</li>
	 * <li>Dispatches the report for delivery via email/S3/SFTP</li>
	 * <li>Returns the generated report file as a download</li>
	 * </ul>
	 *
	 * @param reqObj wrapper containing ReportSpec and productName
	 * @return downloadable file or error response
	 */
	@PostMapping(ReportsConstants.PATH_TRIGGER_REPORT)
	public ResponseEntity<?> triggerReport(@RequestBody CommonRequestObject reqObj) {
		long startNs = System.nanoTime();
		boolean success = false;
		log.info("Manual report trigger received | product={}", reqObj.getProductName());
		try {
			ResponseEntity<?> response = reportGenerationOrchestrator.triggerReport(reqObj);
			success = response != null && response.getStatusCode().is2xxSuccessful();
			return response;
		} finally {
			long durationMs = (System.nanoTime() - startNs) / 1_000_000;
			reportsMetrics.recordReportTrigger(success, durationMs);
		}
	}

	/**
	 * Generates a preview version of a report without saving metadata or
	 * dispatching the report for delivery. Intended for UI preview before
	 * finalizing report configuration.
	 *
	 * @param reqObj wrapper containing ReportSpec and productName
	 * @return downloadable preview file or error response
	 */
	@PostMapping(ReportsConstants.PATH_PREVIEW_REPORT)
	public ResponseEntity<?> triggerPreviewReport(@RequestBody CommonRequestObject reqObj) {
		return reportGenerationOrchestrator.triggerPreviewReport(reqObj);
	}

	@PostMapping(ReportsConstants.PATH_JOBS)
	public ResponseEntity<CommonResponseObject> createReportJob(@RequestBody CommonRequestObject reqObj) {
		long startNs = System.nanoTime();
		boolean success = false;
		try {
			ResponseEntity<CommonResponseObject> response = reportJobCommandService.enqueueReportJob(reqObj);
			success = response.getStatusCode().is2xxSuccessful();
			return response;
		} finally {
			long durationMs = (System.nanoTime() - startNs) / 1_000_000;
			reportsMetrics.recordReportJobCreate(success, durationMs);
		}
	}

	/**
	 * Dedicated async endpoint for long-running report generation.
	 * Returns 202 Accepted with jobId and status=QUEUED.
	 */
	@PostMapping(ReportsConstants.PATH_TRIGGER_REPORT_ASYNC)
	public ResponseEntity<CommonResponseObject> triggerReportAsync(@RequestBody CommonRequestObject reqObj) {
		return createReportJob(reqObj);
	}

	@PostMapping(ReportsConstants.PATH_ETL_REPORT_TRIGGER)
	public ResponseEntity<CommonResponseObject> triggerReportAfterEtl(
			@RequestBody EtlReportTriggerRequest request,
			@RequestHeader(value = "X-ETL-Token", required = false) String callbackToken) {
		return etlReportTriggerService.triggerAfterEtl(request, callbackToken);
	}

	@GetMapping(ReportsConstants.PATH_JOB_DOWNLOAD)
	public ResponseEntity<?> download(@PathVariable String jobId) {
		return reportJobQueryService.download(jobId);
	}

	@GetMapping(ReportsConstants.PATH_JOB_STATUS)
	public ResponseEntity<?> getReportJobStatus(@RequestBody CommonRequestObject commonRequest) {
		return reportJobQueryService.getReportJobStatus(commonRequest);
	}

	@PostMapping(ReportsConstants.PATH_JOB_CANCEL)
	public ResponseEntity<?> cancelReportJob(@RequestBody CommonRequestObject commonRequest) {
		return reportJobQueryService.cancelReportJob(commonRequest);
	}

	@PostMapping(ReportsConstants.PATH_JOB_REQUEUE)
	public ResponseEntity<?> requeueReportJob(@RequestBody CommonRequestObject commonRequest) {
		return reportJobQueryService.requeueReportJob(commonRequest);
	}

	@PostMapping(ReportsConstants.PATH_INQ)
	public ResponseEntity<CommonResponseObject> getById(@RequestBody CommonRequestObject commonRequest) {
		return reportJobQueryService.getById(commonRequest);
	}

	@PostMapping("/search")
	public ResponseEntity<CommonResponseObject> search(@RequestBody CommonRequestObject requestObj) {
		ArchivalSearchRequest payload = RequestMapperUtil.map(requestObj, ArchivalSearchRequest.class);
		payload.setCollectionName(ReportsConstants.COLLECTION_REPORTS_METADATA);
		ArchivalSearchResponse response = archivalSearchService.search(payload);
		if (response.getResults() != null) {
			response.setResults(response.getResults().stream()
					.filter(reportAccessScopeService::canAccessSnapshot)
					.toList());
			response.setTotal(response.getResults().size());
		}
		return ApiResponseHelper.ok("Reports metadata search completed", response);
	}
}
