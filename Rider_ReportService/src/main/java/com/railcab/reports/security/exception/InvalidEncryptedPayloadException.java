package com.railcab.reports.security.exception;

public class InvalidEncryptedPayloadException extends RuntimeException {
	/**
	 * 
	 */
	private static final long serialVersionUID = 1L;

	public InvalidEncryptedPayloadException(String message) {
		super(message);
	}
}
