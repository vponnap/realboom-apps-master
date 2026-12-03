package com.railcab.reports.setup.importconfig.controller;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.railcab.reports.constants.EnumHelper.SaveAction;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.importconfig.dto.BulkImportResult;
import com.railcab.reports.setup.importconfig.service.SystemOnboardingXlsxImportService;
import com.railcab.reports.util.web.ApiResponseHelper;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class SystemOnboardingXlsxImportController {

	private final SystemOnboardingXlsxImportService importService;

	@PostMapping(value = "/api/v1/reports/onboarding/import-xlsx", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<CommonResponseObject> importOnboarding(
			@RequestPart("file") MultipartFile file,
			@RequestParam(required = false) SaveAction action,
			@RequestParam(required = false) String updEncryptionIndex) throws Exception {
		if (file == null || file.isEmpty()) {
			return ApiResponseHelper.badRequest(ReportsConstants.FILE_NULL_OR_EMPTY);
		}
		BulkImportResult result = importService.importWorkbook(file, action, updEncryptionIndex);
		return result.isSuccess()
				? ApiResponseHelper.ok("System onboarding XLSX imported successfully", result)
				: ResponseEntity.badRequest().body(CommonResponseObject.buildResponse(false,
						"System onboarding XLSX imported with validation errors", result,
						org.springframework.http.HttpStatus.BAD_REQUEST.value(), java.time.Instant.now()));
	}
}
