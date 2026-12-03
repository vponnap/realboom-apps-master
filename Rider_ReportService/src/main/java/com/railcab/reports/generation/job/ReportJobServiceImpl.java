package com.railcab.reports.generation.job;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.bson.types.ObjectId;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.archival.service.ArchivalLookupService;
import com.railcab.reports.constants.EnumHelper.DeliveryStatus;
import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.generation.config.ReportConfigService;
import com.railcab.reports.generation.manual.queue.MerchantReportJobService;
import com.railcab.reports.generation.manual.queue.MerchantReportQueueResult;
import com.railcab.reports.generation.orchestration.ReportGenerationOrchestrator;
import com.railcab.reports.generation.metadata.ReportsMetadataStateMachine;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.util.security.SecurityContextUtil;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class ReportJobServiceImpl implements ReportJobCommandService, ReportJobQueryService {

	private static final String KEY_MONGO_OID = "$oid";

	private final ReportsMetadataRepository reportsMetadataRepository;
	private final ObjectMapper objectMapper;
	private final ReportGenerationOrchestrator reportGenerationOrchestrator;
	private final ReportConfigService reportConfigService;
	private final MerchantReportJobService merchantReportJobService;
	private final ArchivalLookupService archivalLookupService;

	public ReportJobServiceImpl(ReportsMetadataRepository reportsMetadataRepository, ObjectMapper objectMapper,
			ReportGenerationOrchestrator reportGenerationOrchestrator, ReportConfigService reportConfigService,
			MerchantReportJobService merchantReportJobService, ArchivalLookupService archivalLookupService) {
		this.reportsMetadataRepository = reportsMetadataRepository;
		this.objectMapper = objectMapper;
		this.reportGenerationOrchestrator = reportGenerationOrchestrator;
		this.reportConfigService = reportConfigService;
		this.merchantReportJobService = merchantReportJobService;
		this.archivalLookupService = archivalLookupService;
	}

	@Override
	public ResponseEntity<CommonResponseObject> enqueueReportJob(CommonRequestObject reqObj) {
		log.info("Report job enqueue requested | product={}", reqObj != null ? reqObj.getProductName() : null);
		if (reqObj == null || reqObj.getRequestObject() == null || !StringUtils.hasText(reqObj.getProductName())) {
			log.warn("Report job enqueue rejected | reason=invalid_request");
			return response(false, ReportsConstants.INVALID_REQUEST, null, HttpStatus.BAD_REQUEST);
		}

		ReportSpec requestSpec = objectMapper.convertValue(reqObj.getRequestObject(), ReportSpec.class);
		ReportSpec spec = resolveConfiguredSpec(reqObj.getProductName(), requestSpec);
		normalizeSpecIdentity(spec, requestSpec);
		if (spec == null || !StringUtils.hasText(spec.getReportCode()) || spec.getVersion() == null) {
			log.warn("Report job enqueue rejected | product={} | requestedReportCode={} | requestedVersion={} | outputFileName={} | reason=spec_not_resolved",
					reqObj.getProductName(), requestSpec.getReportCode(), requestSpec.getVersion(),
					requestSpec.getOutputFileName());
			return response(false, ReportsConstants.INVALID_REQUEST, null, HttpStatus.BAD_REQUEST);
		}
		log.info("Report job spec resolved | product={} | reportCode={} | version={} | reportName={}",
				reqObj.getProductName(), spec.getReportCode(), spec.getVersion(), spec.getOutputFileName());
		applyMerchantRuntimeOptions(spec, requestSpec);
		if (spec.isMerchantSpecific()) {
			return enqueueMerchantReportJobs(reqObj, spec);
		}

		ReportsMetadata metadata = new ReportsMetadata();
		metadata.setProductName(reqObj.getProductName());
		metadata.setReportName(spec.getOutputFileName());
		metadata.setFileName(spec.getOutputFileName());
		metadata.setReportFormat(requestSpec.getReportFormat() != null ? requestSpec.getReportFormat() : spec.getReportFormat());
		metadata.setFileStorageChannel(requestSpec.getFileStorageChannel() != null
				? requestSpec.getFileStorageChannel()
				: spec.getFileStorageChannel());
		metadata.setFileStatus(FileStatusEnum.NOT_STARTED);
		metadata.setProcessingStatus(ProcessingStatus.QUEUED);
		metadata.setDeliveryStatus(DeliveryStatus.PENDING);
		metadata.setQueuedAt(Instant.now());
		metadata.setAttemptCount(0);
		metadata.setRetryable(Boolean.TRUE);
		metadata.setTriggeredBy("USER");
		metadata.setReportCode(spec.getReportCode());
		metadata.setReportVersion(spec.getVersion());
		metadata.setTemplateCode(spec.getTemplateCode());
		metadata.setTemplateVersion(spec.getTemplateVersion());
		metadata.setExecutionType("REPORT_RUN");
		metadata.setExecutionContext(buildExecutionContext(requestSpec));

		ReportsMetadata saved = reportsMetadataRepository.save(metadata);
		log.info("Report job queued | metadataId={} | product={} | reportCode={} | version={} | status={}",
				saved.getId(), saved.getProductName(), saved.getReportCode(), saved.getReportVersion(),
				saved.getProcessingStatus());
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put(ReportsConstants.KEY_JOB_ID, saved.getId());
		payload.put(ReportsConstants.KEY_STATUS, ReportsConstants.JOB_STATUS_QUEUED);
		return response(true, ReportsConstants.JOB_ACCEPTED_MSG, payload, HttpStatus.ACCEPTED);
	}

	private ResponseEntity<CommonResponseObject> enqueueMerchantReportJobs(CommonRequestObject reqObj, ReportSpec spec) {
		String username = SecurityContextUtil.currentUserIdOrDefault(ReportsConstants.ACTOR_SYSTEM);
		MerchantReportQueueResult queueResult;
		log.info("Merchant report job enqueue requested | product={} | reportCode={} | selectionType={}",
				reqObj.getProductName(), spec.getReportCode(), spec.getMerchantSelectionType());
		if (spec.getMerchantSelectionType() == com.railcab.reports.constants.EnumHelper.MerchantSelectionType.ALL) {
			queueResult = merchantReportJobService.enqueueAllMerchants(reqObj, spec, username);
		} else {
			java.util.List<String> merchantIds = spec.getMerchantIds() != null ? spec.getMerchantIds() : java.util.List.of();
			queueResult = merchantReportJobService.enqueueSelectedMerchants(reqObj, spec, merchantIds, username);
		}
		log.info("Merchant report jobs queued | product={} | reportCode={} | batchId={} | status={} | queuedMerchants={}/{}",
				reqObj.getProductName(), spec.getReportCode(), queueResult.batchId(), queueResult.status(),
				queueResult.queuedMerchants(), queueResult.totalMerchants());
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("productName", reqObj.getProductName());
		payload.put("reportName", spec.getOutputFileName());
		payload.put("reportCode", spec.getReportCode());
		payload.put("batchId", queueResult.batchId());
		payload.put("batchStatus", queueResult.status());
		payload.put("totalMerchants", queueResult.totalMerchants());
		payload.put("queuedMerchants", queueResult.queuedMerchants());
		return response(true, "Merchant report executions queued", payload, HttpStatus.ACCEPTED);
	}

	private void applyMerchantRuntimeOptions(ReportSpec spec, ReportSpec requestSpec) {
		if (requestSpec == null) {
			return;
		}
		if (requestSpec.isMerchantSpecific()) {
			spec.setMerchantSpecific(true);
		}
		if (requestSpec.getMerchantSelectionType() != null) {
			spec.setMerchantSelectionType(requestSpec.getMerchantSelectionType());
		}
		if (spec.isMerchantSpecific() && spec.getMerchantSelectionType() == null) {
			spec.setMerchantSelectionType(com.railcab.reports.constants.EnumHelper.MerchantSelectionType.ALL);
		}
		if (requestSpec.getMerchantIds() != null) {
			spec.setMerchantIds(requestSpec.getMerchantIds());
		}
	}

	private ReportSpec resolveConfiguredSpec(String productName, ReportSpec requestSpec) {
		if (StringUtils.hasText(requestSpec.getReportCode()) && requestSpec.getVersion() != null) {
			return reportConfigService.loadSpec(requestSpec.getReportCode(), requestSpec.getVersion(), productName);
		}
		if (!StringUtils.hasText(requestSpec.getOutputFileName())) {
			return null;
		}
		return reportConfigService.loadSpecFromConfiguration(productName, requestSpec.getOutputFileName());
	}

	private void normalizeSpecIdentity(ReportSpec spec, ReportSpec requestSpec) {
		if (spec == null) {
			return;
		}
		if (!StringUtils.hasText(spec.getReportCode()) && requestSpec != null
				&& StringUtils.hasText(requestSpec.getReportCode())) {
			spec.setReportCode(requestSpec.getReportCode());
		}
		if (spec.getVersion() == null) {
			Integer requestVersion = requestSpec != null ? requestSpec.getVersion() : null;
			spec.setVersion(requestVersion != null ? requestVersion : ReportsConstants.DEFAULT_VERSION);
		}
	}

	@Override
	public ResponseEntity<?> getReportJobStatus(CommonRequestObject commonRequest) {
		log.info("Report job status requested");
		ReportsMetadata metadata = findJob(commonRequest);
		if (metadata == null) {
			log.warn("Report job status lookup failed | reason=job_not_found");
			return response(false, ReportsConstants.JOB_NOT_FOUND_MSG, null, HttpStatus.NOT_FOUND);
		}
		log.info("Report job status fetched | metadataId={} | status={} | fileStatus={} | deliveryStatus={}",
				metadata.getId(), metadata.getProcessingStatus(), metadata.getFileStatus(), metadata.getDeliveryStatus());
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put(ReportsConstants.KEY_JOB_ID, metadata.getId());
		payload.put(ReportsConstants.KEY_STATUS, metadata.getProcessingStatus());
		payload.put("fileStatus", metadata.getFileStatus());
		payload.put("deliveryStatus", metadata.getDeliveryStatus());
		payload.put("failureReason", metadata.getFailureReason());
		payload.put("queuedAt", metadata.getQueuedAt());
		payload.put("executionStartTime", metadata.getExecutionStartTime());
		payload.put("executionEndTime", metadata.getExecutionEndTime());
		return response(true, ReportsConstants.JOB_STATUS_FETCHED_MSG, payload, HttpStatus.OK);
	}

	@Override
	public ResponseEntity<?> cancelReportJob(CommonRequestObject commonRequest) {
		log.info("Report job cancel requested");
		ReportsMetadata metadata = findJob(commonRequest);
		if (metadata == null) {
			log.warn("Report job cancel failed | reason=job_not_found");
			return response(false, ReportsConstants.JOB_NOT_FOUND_MSG, null, HttpStatus.NOT_FOUND);
		}
		if (metadata.getProcessingStatus() == ProcessingStatus.SUCCESS
				|| metadata.getProcessingStatus() == ProcessingStatus.GENERATED) {
			log.warn("Report job cancel rejected | metadataId={} | status={}", metadata.getId(),
					metadata.getProcessingStatus());
			return response(false, ReportsConstants.JOB_ALREADY_COMPLETED_MSG, null, HttpStatus.BAD_REQUEST);
		}
		ReportsMetadataStateMachine.markCancellationRequested(metadata);
		reportsMetadataRepository.update(metadata);
		log.info("Report job cancellation requested | metadataId={} | status={}", metadata.getId(),
				metadata.getProcessingStatus());
		return response(true, ReportsConstants.JOB_CANCEL_REQUESTED_MSG, metadata, HttpStatus.OK);
	}

	@Override
	public ResponseEntity<?> requeueReportJob(CommonRequestObject commonRequest) {
		log.info("Report job requeue requested");
		ReportsMetadata metadata = findJob(commonRequest);
		if (metadata == null) {
			log.warn("Report job requeue failed | reason=job_not_found");
			return response(false, ReportsConstants.JOB_NOT_FOUND_MSG, null, HttpStatus.NOT_FOUND);
		}
		ReportsMetadataStateMachine.markQueued(metadata);
		ReportsMetadataStateMachine.clearFailure(metadata);
		metadata.setExecutionStartTime(null);
		metadata.setExecutionEndTime(null);
		metadata.setTotalExecutionDurationMs(null);
		reportsMetadataRepository.update(metadata);
		log.info("Report job requeued | metadataId={} | product={} | reportCode={} | version={}",
				metadata.getId(), metadata.getProductName(), metadata.getReportCode(), metadata.getReportVersion());
		return response(true, ReportsConstants.JOB_REQUEUED_MSG, metadata, HttpStatus.OK);
	}

	@Override
	public ResponseEntity<CommonResponseObject> getById(CommonRequestObject commonRequest) {
		log.info("Report job inquiry requested");
		ReportsMetadata metadata = findJob(commonRequest);
		if (metadata == null) {
			log.warn("Report job inquiry failed | reason=job_not_found");
			return response(false, ReportsConstants.JOB_NOT_FOUND_MSG, null, HttpStatus.NOT_FOUND);
		}
		log.info("Report job inquiry fetched | metadataId={} | product={} | reportCode={} | version={} | status={}",
				metadata.getId(), metadata.getProductName(), metadata.getReportCode(), metadata.getReportVersion(),
				metadata.getProcessingStatus());
		return response(true, ReportsConstants.JOB_LOG_FETCH_SUCCESS, metadata, HttpStatus.OK);
	}

	@Override
	public ResponseEntity<?> download(String jobId) {
		log.info("Report job download requested | metadataId={}", jobId);
		if (!StringUtils.hasText(jobId)) {
			log.warn("Report job download rejected | reason=missing_metadata_id");
			return response(false, ReportsConstants.INVALID_REQUEST, null, HttpStatus.BAD_REQUEST);
		}
		ReportsMetadata metadata = reportsMetadataRepository.findById(jobId).orElse(null);
		if (metadata == null) {
			log.warn("Report job download failed | metadataId={} | reason=job_not_found", jobId);
			return response(false, ReportsConstants.JOB_NOT_FOUND_MSG, null, HttpStatus.NOT_FOUND);
		}
		log.info("Report job download metadata found | metadataId={} | product={} | reportCode={} | status={}",
				metadata.getId(), metadata.getProductName(), metadata.getReportCode(), metadata.getProcessingStatus());
		CommonRequestObject request = new CommonRequestObject();
		request.setProductName(metadata.getProductName());
		request.setRequestObject(metadata);
		return reportGenerationOrchestrator.downloadReport(request);
	}

	private ReportsMetadata findJob(CommonRequestObject request) {
		String jobId = extractJobId(request);
		if (!StringUtils.hasText(jobId)) {
			log.warn("Report job lookup skipped | reason=missing_metadata_id");
			return null;
		}
		log.info("Report job lookup started | metadataId={}", jobId);
		ReportsMetadata metadata = findMetadataInHotStorage(jobId);
		if (metadata != null) {
			log.info("Report job lookup hit hot storage | metadataId={} | status={}", jobId,
					metadata.getProcessingStatus());
			return metadata;
		}
		log.info("Report job lookup missed hot storage; checking archive | metadataId={}", jobId);
		metadata = archivalLookupService.findByIdWithFallback(
				ReportsConstants.COLLECTION_REPORTS_METADATA,
				jobId,
				ReportsMetadata.class);
		if (metadata == null) {
			log.warn("Report job lookup missed archive | metadataId={}", jobId);
		} else {
			log.info("Report job lookup hit archive | metadataId={} | status={}", jobId,
					metadata.getProcessingStatus());
		}
		return metadata;
	}

	private ReportsMetadata findMetadataInHotStorage(String jobId) {
		return reportsMetadataRepository.findById(jobId).orElse(null);
	}

	private String extractJobId(CommonRequestObject request) {
		if (request == null) {
			return null;
		}
		if (StringUtils.hasText(request.getJobId())) {
			log.debug("Report job id extracted from top-level jobId | metadataId={}", request.getJobId());
			return request.getJobId();
		}
		if (StringUtils.hasText(request.getMetadataId())) {
			log.debug("Report job id extracted from top-level metadataId | metadataId={}", request.getMetadataId());
			return request.getMetadataId();
		}
		if (StringUtils.hasText(request.getId())) {
			log.debug("Report job id extracted from top-level id | metadataId={}", request.getId());
			return request.getId();
		}
		if (request.getRequestObject() == null) {
			return null;
		}
		Object requestObject = request.getRequestObject();
		if (requestObject instanceof String value) {
			log.debug("Report job id extracted from requestObject string | metadataId={}", value);
			return value;
		}
		Map<String, Object> payload = objectMapper.convertValue(requestObject, new TypeReference<>() {
		});
		Object jobId = payload.get(ReportsConstants.KEY_JOB_ID);
		if (jobId == null) {
			jobId = payload.get(ReportsConstants.KEY_METADATA_ID);
		}
		if (jobId == null) {
			jobId = payload.get(ReportsConstants.IDWITHOUTUNDESCRORE);
		}
		if (jobId == null) {
			jobId = payload.get(ReportsConstants.ID);
		}
		if (jobId == null) {
			log.debug("Report job id not present in requestObject map");
			return null;
		}
		String extracted = stringifyJobId(jobId);
		log.debug("Report job id extracted from requestObject map | metadataId={}", extracted);
		return extracted;
	}

	private String stringifyJobId(Object jobId) {
		if (jobId == null) {
			return null;
		}
		if (jobId instanceof ObjectId objectId) {
			return objectId.toHexString();
		}
		if (jobId instanceof Map<?, ?> idMap) {
			Object oid = idMap.get(KEY_MONGO_OID);
			if (oid != null) {
				return oid.toString();
			}
		}
		return jobId.toString();
	}

	private Map<String, Object> buildExecutionContext(ReportSpec spec) {
		Map<String, Object> context = new LinkedHashMap<>();
		putIfPresent(context, "reportFrequency", spec.getReportFrequency());
		putIfPresent(context, "manualFromDate", spec.getManualFromDate());
		putIfPresent(context, "manualToDate", spec.getManualToDate());
		putIfPresent(context, "customFromDate", spec.getCustomFromDate());
		putIfPresent(context, "customToDate", spec.getCustomToDate());
		putIfPresent(context, ReportsConstants.CONTEXT_FILTERS, spec.getFilters());
		putIfPresent(context, "filtersRequired", spec.isFiltersRequired());
		putIfPresent(context, "reportFormat", spec.getReportFormat());
		putIfPresent(context, "reportFormats", spec.getReportFormats());
		putIfPresent(context, "fileStorageChannel", spec.getFileStorageChannel());
		putIfPresent(context, "emailSubject", spec.getEmailSubject());
		putIfPresent(context, "emailRecipients", spec.getEmailRecipients());
		putIfPresent(context, "emailCcRecipients", spec.getEmailCcRecipients());
		putIfPresent(context, "merchantSpecific", spec.isMerchantSpecific());
		putIfPresent(context, "merchantSelectionType", spec.getMerchantSelectionType());
		putIfPresent(context, "merchantIds", spec.getMerchantIds());
		putIfPresent(context, "etlJobId", spec.getEtlJobId());
		putIfPresent(context, "etlJobName", spec.getEtlJobName());
		putIfPresent(context, "etlTriggered", spec.getEtlJobId() != null || spec.getEtlJobName() != null);
		return context;
	}

	private void putIfPresent(Map<String, Object> target, String key, Object value) {
		if (value != null) {
			target.put(key, value);
		}
	}

	private ResponseEntity<CommonResponseObject> response(boolean success, String message, Object responseObject,
			HttpStatus status) {
		CommonResponseObject body = CommonResponseObject.buildResponse(success, message, responseObject, status.value(),
				Instant.now());
		return ResponseEntity.status(status).body(body);
	}
}
