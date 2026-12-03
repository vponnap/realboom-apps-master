package com.railcab.reports.setup.templateconfig.controller;

import java.io.IOException;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.service.TemplateConfigService;
import com.railcab.reports.util.web.ApiResponseHelper;
import com.railcab.reports.util.web.RequestMapperUtil;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * REST Controller for managing TemplateConfig entities used in the Reports
 * module.
 * <p>
 * This controller provides APIs for:
 * </p>
 * <ul>
 * <li>Creating template configurations</li>
 * <li>Updating template metadata</li>
 * <li>Fetching a template by ID</li>
 * <li>Fetching all templates with pagination</li>
 * <li>Deleting templates</li>
 * <li>Generating PDF/XLSX preview for template layout</li>
 * </ul>
 * <p>
 * Acts as the entry point for all template-related operations and delegates
 * business logic to {@link TemplateConfigService}.
 * </p>
 * <p>
 * All APIs accept {@link CommonRequestObject} as payload to support flexible
 * request bodies.
 * </p>
 */
@Slf4j
@RestController
@RequestMapping(ReportsConstants.API_TEMPLATECONFIG)
@RequiredArgsConstructor
public class TemplateConfigController {

	private final TemplateConfigService service;
	private final ArchivalSearchService archivalSearchService;

	/**
	 * Creates a new TemplateConfig record.
	 * <p>
	 * Validates the request body and ensures that the template name is provided.
	 * Delegates persistence to
	 * {@link TemplateConfigService#create(TemplateConfig)}.
	 * </p>
	 * 
	 * @param commonRequest incoming request wrapper containing template fields
	 * @return ResponseEntity with creation result and created TemplateConfig object
	 */
	@PostMapping(ReportsConstants.PATH_CREATE)
	public ResponseEntity<CommonResponseObject> create(@RequestBody CommonRequestObject commonRequest) {
		if (commonRequest == null || commonRequest.getRequestObject() == null) {
			throw new IllegalArgumentException(ReportsConstants.INVALID_REQUEST);
		}
		TemplateConfig spec = RequestMapperUtil.map(commonRequest, TemplateConfig.class);
		if (spec.getTemplateName() == null || spec.getTemplateName().isBlank()) {
			throw new IllegalArgumentException(ReportsConstants.TEMPLATE_NAME_REQUIRED);
		}
		TemplateConfig created = service.create(spec);
		return ApiResponseHelper.created(ReportsConstants.TEMPLATE_CREATED_SUCCESS, created);
	}

	/**
	 * Retrieves a TemplateConfig using its ID.
	 * <p>
	 * Returns HTTP 404 if the template is not found.
	 * </p>
	 * 
	 * @param commonRequest request containing template ID
	 * @return ResponseEntity with TemplateConfig data or NOT_FOUND status
	 */
	@PostMapping(ReportsConstants.PATH_INQ)
	public ResponseEntity<CommonResponseObject> getById(@RequestBody CommonRequestObject commonRequest) {
		if (commonRequest == null || commonRequest.getRequestObject() == null) {
			throw new IllegalArgumentException(ReportsConstants.INVALID_REQUEST);
		}
		TemplateConfig spec = RequestMapperUtil.map(commonRequest, TemplateConfig.class);
		if (spec.getId() == null || spec.getId().isBlank()) {
			throw new IllegalArgumentException(ReportsConstants.TEMPLATE_ID_REQUIRED);
		}
		TemplateConfig found = service.getById(spec.getId());
		return ApiResponseHelper.ok(ReportsConstants.TEMPLATE_FETCH_SUCCESS, found);
	}

	@PostMapping("/search")
	public ResponseEntity<CommonResponseObject> search(@RequestBody CommonRequestObject requestObj) {
		ArchivalSearchRequest payload = RequestMapperUtil.map(requestObj, ArchivalSearchRequest.class);
		payload.setCollectionName(ReportsConstants.COLLECTION_TEMPLATE_CONFIG);
		ArchivalSearchResponse response = archivalSearchService.search(payload);
		return ApiResponseHelper.ok("Template search completed", response);
	}

	/**
	 * Retrieves all TemplateConfig records in paginated form.
	 *
	 * <p>
	 * Defaults to page=0 and size=20 if invalid pagination values are provided.
	 * </p>
	 *
	 * @param req wrapper containing pagination parameters (page, size)
	 * @return CommonResponseObject containing paginated template list
	 */
	@PostMapping(ReportsConstants.PATH_GET_ALL)
	public ResponseEntity<CommonResponseObject> getAll(@RequestBody @Valid CommonRequestObject req) {
		if (req == null) {
			throw new IllegalArgumentException(ReportsConstants.REQUEST_OBJECT_INVALID);
		}
		int page = (req.getPage() != null && req.getPage() >= 0) ? req.getPage() : ReportsConstants.DEFAULT_PAGE;
		int size = (req.getSize() != null && req.getSize() > 0 && req.getSize() <= ReportsConstants.MAX_SIZE)
				? req.getSize()
				: ReportsConstants.DEFAULT_SIZE;
		Pageable pageable = PageRequest.of(page, size);
		Page<TemplateConfig> configs = service.getAll(pageable);
		return ApiResponseHelper.ok(ReportsConstants.TEMPLATE_FETCH_ALL_SUCCESS, configs);
	}

	/**
	 * Updates an existing TemplateConfig.
	 * <p>
	 * Requires a valid template ID. Performs update via the service layer.
	 * </p>
	 * 
	 * @param commonRequest incoming request containing updated template fields
	 * @return ResponseEntity containing updated TemplateConfig or error details
	 */
	@PostMapping(ReportsConstants.PATH_UPDATE)
	public ResponseEntity<CommonResponseObject> update(@RequestBody CommonRequestObject commonRequest) {
		if (commonRequest == null || commonRequest.getRequestObject() == null) {
			throw new IllegalArgumentException(ReportsConstants.INVALID_REQUEST);
		}
		TemplateConfig spec = RequestMapperUtil.map(commonRequest, TemplateConfig.class);
		if (spec.getId() == null || spec.getId().isBlank()) {
			throw new IllegalArgumentException(ReportsConstants.TEMPLATE_ID_REQUIRED_FOR_UPDATE);
		}
		TemplateConfig updatedSpec = service.update(spec);
		return ApiResponseHelper.ok(ReportsConstants.TEMPLATE_UPDATE_SUCCESS, updatedSpec);
	}

	/**
	 * Deletes a TemplateConfig based on the provided template ID.
	 * <p>
	 * If template does not exist, a success response is still returned with a
	 * message indicating that no record was found.
	 * </p>
	 * 
	 * @param reqObj request containing template ID
	 * @return deletion result wrapped in CommonResponseObject
	 */
	@PostMapping(ReportsConstants.PATH_DELETE)
	public ResponseEntity<CommonResponseObject> delete(@RequestBody CommonRequestObject reqObj) {
		if (reqObj == null || reqObj.getRequestObject() == null) {
			throw new IllegalArgumentException(ReportsConstants.INVALID_REQUEST);
		}
		TemplateConfig spec = RequestMapperUtil.map(reqObj, TemplateConfig.class);
		if (spec.getId() == null || spec.getId().isBlank()) {
			throw new IllegalArgumentException(ReportsConstants.TEMPLATE_ID_REQUIRED_FOR_DELETE);
		}
		TemplateConfig deleted = service.deleteById(spec.getId());
		return ApiResponseHelper.ok(ReportsConstants.TEMPLATE_DELETE_SUCCESS, deleted);
	}

	/**
	 * Generates a preview file (PDF or XLSX) for the given TemplateConfig.
	 * <p>
	 * This is used in the UI to display formatting and layout before saving the
	 * template.
	 * </p>
	 * <p>
	 * The returned file is streamed as byte array and rendered inline. File format
	 * is determined by {@link TemplateConfig#getReportFormat()}.
	 * </p>
	 * 
	 * @param reqObj request containing the template definition
	 * @return ResponseEntity streaming PDF/XLSX preview
	 * @throws IOException if preview generation fails
	 */
	@PostMapping(value = ReportsConstants.PATH_PREVIEW, produces = MediaType.APPLICATION_OCTET_STREAM_VALUE)
	public ResponseEntity<byte[]> generatePreview(@RequestBody CommonRequestObject reqObj) {
		try {
			if (reqObj == null || reqObj.getRequestObject() == null) {
				return ResponseEntity.badRequest().build();
			}
			TemplateConfig spec = RequestMapperUtil.map(reqObj, TemplateConfig.class);
			byte[] preview = service.generatePreview(spec);
			if (preview == null || preview.length == 0) {
				return ResponseEntity.noContent().build();
			}
			String fileName = spec.getReportFormat() != null
					&& ReportsConstants.REPORT_FORMAT_PDF.equalsIgnoreCase(spec.getReportFormat().name())
							? ReportsConstants.PREVIEW_FILE_NAME_PDF
							: ReportsConstants.PREVIEW_FILE_NAME_XLSX;
			return ResponseEntity.ok()
					.header(HttpHeaders.CONTENT_DISPOSITION,
							ReportsConstants.INLINE_CONTENT_DISPOSITION_PREFIX + fileName + ReportsConstants.DOUBLE_QUOTE)
					.contentLength(preview.length).contentType(MediaType.APPLICATION_OCTET_STREAM).body(preview);
		} catch (Exception ex) {
			log.error(ReportsConstants.LOG_TEMPLATE_PREVIEW_ERROR, ex);
			return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
		}
	}

	@PutMapping(ReportsConstants.PATH_ROLLBACK_TEMPLATE)
	public ResponseEntity<CommonResponseObject> rollbackTemplate(
			@PathVariable(ReportsConstants.PATHVAR_TEMPLATE_ID) String templateId,
			@PathVariable(ReportsConstants.PATHVAR_VERSION) Integer version) {

		if (templateId == null || templateId.isBlank()) {
			throw new IllegalArgumentException(ReportsConstants.TEMPLATE_ID_REQUIRED);
		}
		if (version == null || version <= 0) {
			throw new IllegalArgumentException(ReportsConstants.VERSION_REQUIRED);
		}
		TemplateConfig rolledBack = service.rollbackTemplate(templateId, version);
		return ApiResponseHelper.ok(ReportsConstants.TEMPLATE_ROLLBACK_SUCCESS, rolledBack);
	}

}
