package com.railcab.reports.notification.exception;

public class MailSendFailedException extends RuntimeException {
	/**
	 * 
	 */
	private static final long serialVersionUID = 4390361621584611626L;

	public MailSendFailedException(String message) {
		super(message);
	}

	public MailSendFailedException(String message, Throwable cause) {
		super(message, cause);
	}
}
