package com.railcab.reports.dto;

import java.time.Instant;
import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ApiError {

	private String code;
	private String message;
	private String path;
	private int status;
	private Instant timestamp;
	private Map<String, Object> details;

	public ApiError(String code, String message) {
		this.code = code;
		this.message = message;
	}
}
