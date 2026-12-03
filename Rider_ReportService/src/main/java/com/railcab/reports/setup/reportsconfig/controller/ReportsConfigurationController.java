package com.railcab.reports.setup.reportsconfig.controller;

import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.reports.archival.dto.ArchivalSearchRequest;
import com.railcab.reports.archival.dto.ArchivalSearchResponse;
import com.railcab.reports.archival.service.ArchivalSearchService;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.reportsconfig.dto.DeleteReportSpecRequest;
import com.railcab.reports.setup.reportsconfig.dto.ReportFormatInfoDTO;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.observability.ReportsMetrics;
import com.railcab.reports.setup.reportsconfig.service.ReportsConfigurationService;
import com.railcab.reports.execution.ReportAccessScopeService;
import com.railcab.reports.util.web.ApiResponseHelper;
import com.railcab.reports.util.HelperUtil;
import com.railcab.reports.util.web.RequestMapperUtil;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * REST controller responsible for managing report configurations within the
 * Reports module.
 *
 * <p>
 * This controller provides APIs to:
 * </p>
 * <ul>
 * <li>Create report configurations</li>
 * <li>Update existing configurations</li>
 * <li>Fetch configurations by ID</li>
 * <li>Fetch all configurations with pagination</li>
 * <li>Delete configurations</li>
 * <li>Fetch supported report formats</li>
 * </ul>
 *
 * <p>
 * All API responses follow a common response structure using
 * {@link CommonResponseObject}.
 * </p>
 */
@Slf4j
@RestController
@RequestMapping(ReportsConstants.API_REPORTSCONFIG)
@RequiredArgsConstructor
public class ReportsConfigurationController {

	private final ReportsConfigurationService service;
	private final ArchivalSearchService archivalSearchService;
	private final ReportsMetrics reportsMetrics;
	private final ReportAccessScopeService reportAccessScopeService;

	private final HelperUtil helperUtil;

	/**
	 * Creates a new report configuration.
	 */
	@PostMapping(ReportsConstants.PATH_CREATE)
	public ResponseEntity<CommonResponseObject> createReport(@RequestBody CommonRequestObject commonRequest) {
		long startNs = System.nanoTime();
		boolean success = false;
		helperUtil.validateRequest(commonRequest, ReportsConstants.REQUEST_BODY_NULL);
		ReportsConfiguration config = RequestMapperUtil.map(commonRequest, ReportsConfiguration.class);
		boolean autoSave = Boolean.TRUE.equals(commonRequest.getAutoSave());
		try {
			ReportsConfiguration saved = service.createOrUpdateReportConfiguration(config, autoSave);
			success = true;
			return ApiResponseHelper.created(
					autoSave ? ReportsConstants.DRAFT_AUTOSAVED_SUCCESS : ReportsConstants.REPORT_CONFIG_CREATE_SUCCESS,
					saved);
		} finally {
			long durationMs = (System.nanoTime() - startNs) / 1_000_000;
			reportsMetrics.recordReportConfigCreate(success, autoSave, durationMs);
		}
	}


	/**
	 * Updates an existing report configuration using its ID.
	 */
	@PostMapping(ReportsConstants.PATH_UPDATE)
	public ResponseEntity<CommonResponseObject> updateReport(@RequestBody CommonRequestObject commonRequest) {
		helperUtil.validateRequest(commonRequest, ReportsConstants.REQUEST_BODY_NULL);
		ReportsConfiguration config = RequestMapperUtil.map(commonRequest, ReportsConfiguration.class);
		if (config.getId() == null || config.getId().isBlank()) {
			throw new IllegalArgumentException(ReportsConstants.REPORT_CONFIG_ID_REQUIRED);
		}
		ReportsConfiguration updated = service.updateReportConfiguration(config.getId(), config);
		return ApiResponseHelper.ok(ReportsConstants.REPORT_CONFIG_UPDATE_SUCCESS, updated);
	}

	/**
	 * Retrieves a report configuration by its ID.
	 */
	@PostMapping(ReportsConstants.PATH_INQ)
	public ResponseEntity<CommonResponseObject> getById(@RequestBody CommonRequestObject commonRequest) {

		helperUtil.validateRequest(commonRequest, ReportsConstants.REQUEST_BODY_NULL);

		ReportsConfiguration config = RequestMapperUtil.map(commonRequest, ReportsConfiguration.class);

		if (config.getId() == null || config.getId().isBlank()) {
			throw new IllegalArgumentException(ReportsConstants.REPORT_CONFIG_ID_REQUIRED);
		}

		ReportsConfiguration result = service.getReportConfigurationById(config.getId());

		return ApiResponseHelper.ok(ReportsConstants.REPORT_CONFIG_FETCH_SUCCESS, result);
	}

	@PostMapping("/search")
	public ResponseEntity<CommonResponseObject> search(@RequestBody CommonRequestObject requestObj) {
		ArchivalSearchRequest payload = RequestMapperUtil.map(requestObj, ArchivalSearchRequest.class);
		payload.setCollectionName(ReportsConstants.COLLECTION_REPORTS_CONFIG);
		ArchivalSearchResponse response = archivalSearchService.search(payload);
		filterSearchResponse(response);
		return ApiResponseHelper.ok("Reports configuration search completed", response);
	}

	@SuppressWarnings("unchecked")
	private void filterSearchResponse(ArchivalSearchResponse response) {
		if (response == null || response.getResults() == null) {
			return;
		}
		List<Map<String, Object>> filteredConfigs = response.getResults().stream()
				.map(config -> {
					Object specs = config.get("reportSpecifications");
					if (specs instanceof List<?> specList) {
						List<Map<String, Object>> visibleSpecs = specList.stream()
								.filter(Map.class::isInstance)
								.map(spec -> (Map<String, Object>) spec)
								.filter(reportAccessScopeService::canAccessSnapshot)
								.toList();
						config.put("reportSpecifications", visibleSpecs);
					}
					return config;
				})
				.filter(config -> {
					Object specs = config.get("reportSpecifications");
					return !(specs instanceof List<?> specList) || !specList.isEmpty();
				})
				.toList();
		response.setResults(filteredConfigs);
		response.setTotal(filteredConfigs.size());
	}

	/**
	 * Fetches all report configurations with pagination.
	 */
	@PostMapping(ReportsConstants.PATH_GET_ALL)
	public ResponseEntity<CommonResponseObject> getAll(
			@RequestBody(required = false) CommonRequestObject commonRequest) {

		if (commonRequest == null) {
			throw new IllegalArgumentException(ReportsConstants.INVALID_REQUEST);
		}

		int page = commonRequest.getPage() != null && commonRequest.getPage() >= 0 ? commonRequest.getPage()
				: ReportsConstants.DEFAULT_PAGE;

		int size = commonRequest.getSize() != null && commonRequest.getSize() > 0
				? Math.min(commonRequest.getSize(), ReportsConstants.MAX_SIZE)
				: ReportsConstants.DEFAULT_SIZE;

		Pageable pageable = PageRequest.of(page, size);

		Page<ReportsConfiguration> result = service.getAllReportConfigurations(pageable);

		return ApiResponseHelper.ok(ReportsConstants.ALL_REPORTSCONFIG_FETCH_SUCCESS, result);
	}

	/**
	 * Deletes a report configuration using its ID.
	 */
	@PostMapping(ReportsConstants.PATH_DELETE)
	public ResponseEntity<CommonResponseObject> delete(@RequestBody CommonRequestObject commonRequest) {

		if (commonRequest == null || commonRequest.getRequestObject() == null) {
			throw new IllegalArgumentException(ReportsConstants.INVALID_REQUEST);
		}

		ReportsConfiguration config = RequestMapperUtil.map(commonRequest, ReportsConfiguration.class);

		String id = config.getId();
		if (id == null || id.isBlank()) {
			throw new IllegalArgumentException(ReportsConstants.REPORT_CONFIG_ID_REQUIRED);
		}

		service.deleteConfigById(id);

		return ApiResponseHelper.ok(ReportsConstants.REPORT_CONFIG_DELETE_SUCCESS, null);
	}

	/**
	 * Retrieves supported report formats for a given product.
	 */
	@PostMapping(ReportsConstants.PATH_REPORT_TYPE_FORMATS)
	public ResponseEntity<CommonResponseObject> getReportFormats(@RequestBody CommonRequestObject commonRequest) {
		if (commonRequest == null || commonRequest.getRequestObject() == null) {
			throw new IllegalArgumentException(ReportsConstants.REQUEST_BODY_NULL);
		}
		ReportsConfiguration config = RequestMapperUtil.map(commonRequest, ReportsConfiguration.class);
		String productName = config.getProductName();
		if (productName == null || productName.isBlank()) {
			throw new IllegalArgumentException(ReportsConstants.PRODUCT_NAME_IS_REQUIRED);
		}
		List<ReportFormatInfoDTO> formats = service.getReportFormats(productName);
		return ApiResponseHelper.ok(ReportsConstants.REPORT_FORMATS_FETCH_SUCCESS, formats);
	}

	@PutMapping(ReportsConstants.PATH_ROLLBACK_REPORT)
	public ResponseEntity<CommonResponseObject> rollbackReport(@PathVariable(ReportsConstants.PATHVAR_REPORT_CODE) String reportCode,
			@PathVariable(ReportsConstants.PATHVAR_VERSION) Integer version) {

		if (reportCode == null || reportCode.isBlank()) {
			throw new IllegalArgumentException(ReportsConstants.REPORT_CODE_REQUIRED);
		}

		if (version == null || version <= 0) {
			throw new IllegalArgumentException(ReportsConstants.INVALID_VERSION);
		}

		ReportSpec rolledBack = service.rollbackReport(reportCode, version);

		return ApiResponseHelper.ok(ReportsConstants.REPORT_ROLLBACK_SUCCESS, rolledBack);
	}

	@PostMapping(ReportsConstants.PATH_REPORT_DELETE)
	public ResponseEntity<CommonResponseObject> deleteReportSpec(@RequestBody CommonRequestObject request) {

		if (request == null || request.getRequestObject() == null) {
			return ApiResponseHelper.badRequest(ReportsConstants.REQUEST_BODY_NULL);
		}

		DeleteReportSpecRequest config = RequestMapperUtil.map(request, DeleteReportSpecRequest.class);

		if (config.getProductName() == null || config.getProductName().isBlank()) {
			return ApiResponseHelper.badRequest(ReportsConstants.PRODUCT_NAME_IS_REQUIRED);
		}

		if (config.getReportCode() == null || config.getReportCode().isBlank()) {
			return ApiResponseHelper.badRequest(ReportsConstants.REPORT_CODE_REQUIRED);
		}

		ReportSpec deleted = service.deleteReportSpec(config.getProductName(), config.getReportCode());

		return ApiResponseHelper.ok(ReportsConstants.REPORT_DELETE_SUCCESS, deleted);
	}


}
