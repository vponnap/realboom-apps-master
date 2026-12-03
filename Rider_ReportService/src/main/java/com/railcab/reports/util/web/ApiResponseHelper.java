package com.railcab.reports.util.web;

import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonResponseObject;

public final class ApiResponseHelper {

	public static ResponseEntity<CommonResponseObject> ok(Object data) {
		return ResponseEntity.ok(CommonResponseObject.buildResponse(true, ReportsConstants.OPERATION_SUCCESS, data,
				HttpStatus.OK.value(), Instant.now()));
	}

	public static ResponseEntity<CommonResponseObject> ok(String message, Object data) {
		return ResponseEntity
				.ok(CommonResponseObject.buildResponse(true, message, data, HttpStatus.OK.value(), Instant.now()));
	}

	public static ResponseEntity<CommonResponseObject> notFound() {
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(CommonResponseObject.buildResponse(false,
				ReportsConstants.SEARCH_NO_RECORD_FOUND, null, HttpStatus.NOT_FOUND.value(), Instant.now()));
	}

	public static ResponseEntity<CommonResponseObject> notFound(String message) {
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(
				CommonResponseObject.buildResponse(false, message, null, HttpStatus.NOT_FOUND.value(), Instant.now()));
	}

	public static ResponseEntity<CommonResponseObject> error(Exception e) {
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
				.body(CommonResponseObject.buildResponse(false,
						ReportsConstants.OPERATION_FAILED + " " + e.getMessage(), null,
						HttpStatus.INTERNAL_SERVER_ERROR.value(), Instant.now()));
	}

	public static ResponseEntity<CommonResponseObject> created(String message, Object data) {
		return ResponseEntity.status(HttpStatus.CREATED).body(
				CommonResponseObject.buildResponse(true, message, data, HttpStatus.CREATED.value(), Instant.now()));
	}

	public static ResponseEntity<CommonResponseObject> badRequest(String message) {
		return ResponseEntity.badRequest().body(CommonResponseObject.buildResponse(false, message, null,
				HttpStatus.BAD_REQUEST.value(), Instant.now()));
	}

	public static ResponseEntity<CommonResponseObject> conflict(String message) {
		return ResponseEntity.status(HttpStatus.CONFLICT).body(
				CommonResponseObject.buildResponse(false, message, null, HttpStatus.CONFLICT.value(), Instant.now()));
	}

	public static ResponseEntity<CommonResponseObject> error(String message, Object error) {
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(CommonResponseObject.buildResponse(false,
				message, error, HttpStatus.INTERNAL_SERVER_ERROR.value(), Instant.now()));
	}

	public static ResponseEntity<CommonResponseObject> forbidden(String message) {
		CommonResponseObject response = new CommonResponseObject();
		response.setSuccess(false);
		response.setMessage(message);
		response.setStatusCode(HttpStatus.FORBIDDEN.value());
		return new ResponseEntity<>(response, HttpStatus.FORBIDDEN);


	}
	public static ResponseEntity<CommonResponseObject> loginSuccess(
	        String message,
	        Object loginData) {

	    return ResponseEntity.ok(
	            CommonResponseObject.buildResponse(
	                    true,
	                    message,
	                    loginData,
	                    HttpStatus.OK.value(),
	                    Instant.now()
	            )
	    );
	}


}
