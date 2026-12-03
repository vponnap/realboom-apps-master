package com.railcab.reports.notification.email.smtp;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import com.railcab.reports.notification.model.MailConfig;

/**
 * Service interface responsible for sending emails using an SMTP provider.
 * 
 * <p>
 * This service is used by the reporting engine to deliver generated reports
 * (PDF/XLSX/CSV) as email attachments. The actual email sending is performed
 * asynchronously using a configured {@link Executor}, ensuring non-blocking
 * report generation workflows.
 * </p>
 *
 * <p>
 * Responsibilities include:
 * </p>
 * <ul>
 * <li>Sending email notifications with attachments</li>
 * <li>Supporting file content provided as a {@link CompletableFuture}</li>
 * <li>Selecting provider configuration based on product/module</li>
 * <li>Handling SMTP authentication, content type, and message metadata</li>
 * </ul>
 */
public interface SMTPService {

	/**
	 * Sends an email asynchronously with an attachment (PDF/XLS/CSV) over SMTP.
	 *
	 * <p>
	 * The file content is provided as a {@link CompletableFuture}, allowing the
	 * system to generate the report in parallel while preparing email delivery. The
	 * email action runs asynchronously using the provided executor.
	 * </p>
	 *
	 * @param productName the product/module name used to fetch SMTP configuration.
	 * @param toEmail     list of primary recipients.
	 * @param ccEmail     list of CC recipients (may be empty or null).
	 * @param subject     subject of the email.
	 * @param filename    the filename for the attachment.
	 * @param fileFuture  a future resolving to the file content (byte array).
	 * @param contentType MIME type of the attachment (e.g., "application/pdf",
	 *                    "application/vnd.ms-excel").
	 * @param mailconf    SMTP configuration details such as host, port, username,
	 *                    password, TLS settings.
	 * @param taskExecx   executor for running the email-sending task
	 *                    asynchronously.
	 *
	 * @return a {@link CompletableFuture} that completes when the email is
	 *         successfully sent, or completes exceptionally if sending fails.
	 */
	CompletableFuture<Void> sendEmailAsync(String productName, List<String> toEmail, List<String> ccEmail,
			String subject, String filename, CompletableFuture<byte[]> fileFuture, String contentType,
			MailConfig mailconf, Executor taskExecx, String htmlBody);
}
