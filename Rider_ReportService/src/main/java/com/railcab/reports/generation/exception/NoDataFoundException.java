package com.railcab.reports.generation.exception;

public class NoDataFoundException extends RuntimeException {
	/**
	 * 
	 */
	private static final long serialVersionUID = 1L;

	public NoDataFoundException(String message) {
		super(message);
	}
	private String code;

	public NoDataFoundException(String message, String code) {
		super(message);
		this.code = code;
	}

	public String getCode() {
		return code;
	}
}
