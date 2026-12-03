package com.railcab.reports.generation.exception;

public class ReportLimitExceededException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public ReportLimitExceededException(String message, Throwable cause) {
		super(message, cause);
	}
}
