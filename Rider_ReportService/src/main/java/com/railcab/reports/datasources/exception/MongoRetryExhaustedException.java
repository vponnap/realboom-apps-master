package com.railcab.reports.datasources.exception;

public class MongoRetryExhaustedException extends RuntimeException {
    /**
	 * 
	 */
	private static final long serialVersionUID = -5513951448668246463L;

	public MongoRetryExhaustedException(String message, Throwable cause) {
        super(message, cause);
    }
}
