package com.railcab.reports.security.exception;

public class InvalidAESKeyException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public InvalidAESKeyException(String message) {
		super(message);
	}
}
