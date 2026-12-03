package com.railcab.reports.setup.helper.controller;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.security.dto.AESPublicKeyVO;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.exceptions.ExternalSystemException;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.util.web.ApiResponseHelper;
import com.railcab.reports.util.HelperUtil;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping(ReportsConstants.API_HELPER)
@RequiredArgsConstructor
@Slf4j
public class HelperController {

	private final HelperUtil helperUtil;

	@PostMapping(
		value = ReportsConstants.PATH_AES,
		consumes = { MediaType.APPLICATION_JSON_VALUE, MediaType.APPLICATION_XML_VALUE },
		produces = { MediaType.APPLICATION_JSON_VALUE, MediaType.APPLICATION_XML_VALUE }
	)
	public ResponseEntity<CommonResponseObject> getAesPreToken(
			@RequestHeader(value = ReportsConstants.HEADER_CORRELATION_ID, required = false) String correlationId,
			@RequestBody @Valid CommonRequestObject request) {
		log.info(ReportsConstants.LOG_AES_PRETOKEN_REQUEST_RECEIVED, correlationId);
		try {
			helperUtil.validateRequest(request, ReportsConstants.INVALID_AES_REQUEST);
			AESPublicKeyVO aesKey = helperUtil.getAesKey(true);
			return ApiResponseHelper.ok(ReportsConstants.AES_PRETOKEN_SUCCESS, aesKey);
		} catch (IllegalArgumentException ex) {
			log.warn(ReportsConstants.LOG_INVALID_AES_REQUEST, correlationId, ex);
			return ApiResponseHelper.badRequest(ex.getMessage());
		} catch (ExternalSystemException ex) {
			log.error(ReportsConstants.LOG_AES_INFRA_FAILURE, correlationId, ex);
			return ApiResponseHelper.error(ReportsConstants.AES_SERVICE_UNAVAILABLE, ex.getMessage());
		} catch (ServiceOperationException ex) {
			log.error(ReportsConstants.LOG_AES_PRETOKEN_FAILED, correlationId, ex);
			return ApiResponseHelper.error(ReportsConstants.AES_PRETOKEN_FAILED, ex.getMessage());
		} catch (Exception ex) {
			log.error(ReportsConstants.LOG_AES_UNEXPECTED_ERROR, correlationId, ex);
			return ApiResponseHelper.error(ReportsConstants.AES_UNEXPECTED_ERROR, ex.getMessage());
		}
	}
}
