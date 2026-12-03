package com.railcab.reports.setup.audit.service;

import com.railcab.reports.setup.audit.model.AuditLogEntry;

public interface AuditLogService {
	/**
	 * Persists an audit log entry capturing details of an incoming HTTP request
	 * and its corresponding response. This method is typically invoked from
	 * an interceptor after request completion to ensure end-to-end traceability.
	 *
	 * @param entry the {@link AuditLogEntry} containing audit metadata such as
	 *              user information, request details, execution time, headers,
	 *              and payloads.
	 */
	void log(AuditLogEntry entry);

	/**
	 * Retrieves a specific audit log entry using its unique identifier.
	 * This is primarily used to fetch detailed audit information for
	 * inspection, troubleshooting, or compliance purposes.
	 *
	 * @param id the unique identifier of the audit log entry.
	 * @return the {@link AuditLogEntry} associated with the given ID.
	 */
	AuditLogEntry getAuditlogById(String id);

}
