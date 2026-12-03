package com.railcab.reports.generation.etl;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.railcab.reports.constants.EnumHelper.EtlTriggerMode;
import com.railcab.reports.constants.EnumHelper.ReportExecutionMode;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.generation.config.ReportConfigService;
import com.railcab.reports.generation.job.ReportJobCommandService;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class EtlReportTriggerService {

	private final ReportConfigService reportConfigService;
	private final ReportJobCommandService reportJobCommandService;

	public ResponseEntity<CommonResponseObject> triggerAfterEtl(EtlReportTriggerRequest request, String callbackToken) {
		if (request == null || !StringUtils.hasText(request.getProductName())) {
			return response(false, ReportsConstants.INVALID_REQUEST, null, HttpStatus.BAD_REQUEST);
		}
		if (!ReportsConstants.STATUS_SUCCESS.equalsIgnoreCase(request.getEtlStatus())) {
			return response(false, "ETL callback ignored because status is not SUCCESS", buildIgnoredPayload(request),
					HttpStatus.ACCEPTED);
		}

		SystemConfiguration systemConfig = reportConfigService.fetchSystemConfig(request.getProductName());
		if (systemConfig == null || Boolean.FALSE.equals(systemConfig.getActive())) {
			return response(false, "System configuration is missing or inactive", null, HttpStatus.NOT_FOUND);
		}
		if (!Boolean.TRUE.equals(systemConfig.getEtlIntegrationEnabled())) {
			return response(false, "ETL integration is disabled for this product", null, HttpStatus.FORBIDDEN);
		}
		if (systemConfig.getEtlTriggerMode() != null && systemConfig.getEtlTriggerMode() != EtlTriggerMode.CALLBACK) {
			return response(false, "ETL callback trigger mode is not enabled for this product", null,
					HttpStatus.FORBIDDEN);
		}
		if (StringUtils.hasText(systemConfig.getEtlCallbackToken())
				&& !systemConfig.getEtlCallbackToken().equals(callbackToken)) {
			return response(false, "Invalid ETL callback token", null, HttpStatus.UNAUTHORIZED);
		}

		ReportSpec configuredSpec = resolveConfiguredSpec(request);
		if (configuredSpec == null) {
			return response(false, "Report specification not found for ETL callback", null, HttpStatus.NOT_FOUND);
		}
		if (!Boolean.TRUE.equals(configuredSpec.getEtlEnabled())
				|| !Boolean.TRUE.equals(configuredSpec.getTriggerReportOnEtlCompletion())) {
			return response(false, "ETL trigger is disabled for this report", null, HttpStatus.FORBIDDEN);
		}
		if (!configuredSpec.supportsExecutionMode(ReportExecutionMode.ETL)) {
			return response(false, "Report does not support ETL execution mode", null, HttpStatus.FORBIDDEN);
		}
		if (StringUtils.hasText(configuredSpec.getEtlJobName())
				&& !configuredSpec.getEtlJobName().equalsIgnoreCase(request.getEtlJobName())) {
			return response(false, "ETL job is not allowed to trigger this report", null, HttpStatus.FORBIDDEN);
		}

		CommonRequestObject reportJobRequest = new CommonRequestObject();
		reportJobRequest.setProductName(request.getProductName());
		reportJobRequest.setRequestObject(buildRuntimeReportSpec(configuredSpec, request));
		log.info("ETL callback accepted; queuing report job | product={} | reportCode={} | etlJobId={}",
				request.getProductName(), configuredSpec.getReportCode(), request.getEtlJobId());
		return reportJobCommandService.enqueueReportJob(reportJobRequest);
	}

	private ReportSpec resolveConfiguredSpec(EtlReportTriggerRequest request) {
		if (StringUtils.hasText(request.getReportCode())) {
			Integer version = request.getReportVersion();
			if (version == null) {
				version = ReportsConstants.DEFAULT_VERSION;
			}
			return reportConfigService.loadSpec(request.getReportCode(), version, request.getProductName());
		}
		if (!StringUtils.hasText(request.getOutputFileName())) {
			return null;
		}
		return reportConfigService.loadSpecFromConfiguration(request.getProductName(), request.getOutputFileName());
	}

	private ReportSpec buildRuntimeReportSpec(ReportSpec configuredSpec, EtlReportTriggerRequest request) {
		ReportSpec runtimeSpec = new ReportSpec();
		runtimeSpec.setReportCode(configuredSpec.getReportCode());
		runtimeSpec.setVersion(configuredSpec.getVersion());
		runtimeSpec.setOutputFileName(configuredSpec.getOutputFileName());
		runtimeSpec.setCustomFromDate(request.getFromDate());
		runtimeSpec.setCustomToDate(request.getToDate());
		runtimeSpec.setFilters(request.getFilters());
		runtimeSpec.setReportFormat(request.getReportFormat());
		runtimeSpec.setReportFormats(request.getReportFormats());
		runtimeSpec.setFileStorageChannel(request.getFileStorageChannel());
		runtimeSpec.setEtlJobId(request.getEtlJobId());
		runtimeSpec.setEtlJobName(request.getEtlJobName());
		return runtimeSpec;
	}

	private Map<String, Object> buildIgnoredPayload(EtlReportTriggerRequest request) {
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("productName", request.getProductName());
		payload.put("reportCode", request.getReportCode());
		payload.put("etlJobId", request.getEtlJobId());
		payload.put("etlStatus", request.getEtlStatus());
		return payload;
	}

	private ResponseEntity<CommonResponseObject> response(boolean success, String message, Object responseObject,
			HttpStatus status) {
		CommonResponseObject body = CommonResponseObject.buildResponse(success, message, responseObject, status.value(),
				Instant.now());
		return ResponseEntity.status(status).body(body);
	}
}
