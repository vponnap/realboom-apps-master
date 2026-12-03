package com.railcab.reports.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
@Builder
public class CommonResponseObject {

	private boolean success; // Indicates if the operation was successful
	private String message; // Optional message (e.g., success info or error details)
	private Object responseObject; // Payload of the response
	private int statusCode; // HTTP status code or custom status code
	private Instant timestamp;

	public static CommonResponseObject buildResponse(boolean success, String message, Object responseObject,
			int statusCode, Instant timestamp) {
		CommonResponseObject commonResponseObject = new CommonResponseObject();
		commonResponseObject.setSuccess(success);
		commonResponseObject.setMessage(message);
		commonResponseObject.setResponseObject(responseObject);
		commonResponseObject.setStatusCode(statusCode);
		commonResponseObject.setTimestamp(timestamp);
		return commonResponseObject;
	}
}
