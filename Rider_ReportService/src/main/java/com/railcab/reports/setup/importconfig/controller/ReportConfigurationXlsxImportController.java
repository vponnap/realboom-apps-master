package com.railcab.reports.setup.importconfig.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.importconfig.dto.BulkImportResult;
import com.railcab.reports.setup.importconfig.service.ReportConfigurationXlsxImportService;
import com.railcab.reports.util.web.ApiResponseHelper;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class ReportConfigurationXlsxImportController {

	private final ReportConfigurationXlsxImportService importService;

	@PostMapping(value = "/api/v1/reports/reports-configuration/import-xlsx", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<CommonResponseObject> importReportConfiguration(
			@RequestPart("file") MultipartFile file,
			@RequestParam(defaultValue = "false") boolean autoSave) throws Exception {
		if (file == null || file.isEmpty()) {
			return ApiResponseHelper.badRequest(ReportsConstants.FILE_NULL_OR_EMPTY);
		}
		BulkImportResult result = importService.importWorkbook(file, autoSave);
		if (result.isSuccess()) {
			return ApiResponseHelper.ok("Report configuration XLSX imported successfully", result);
		}
		return ResponseEntity.badRequest().body(CommonResponseObject.buildResponse(false,
				"Report configuration XLSX imported with validation errors", result, HttpStatus.BAD_REQUEST.value(),
				java.time.Instant.now()));
	}
}
