package com.railcab.reports.security.exception;

public class MissingEncryptionIndexException extends RuntimeException {
	/**
	 * 
	 */
	private static final long serialVersionUID = 1L;

	public MissingEncryptionIndexException(String message) {
		super(message);
	}
}
