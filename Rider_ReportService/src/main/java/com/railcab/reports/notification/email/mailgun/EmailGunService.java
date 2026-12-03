package com.railcab.reports.notification.email.mailgun;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import com.railcab.reports.notification.model.MailConfig;

/**
 * Service interface for sending emails using Mailgun with support for
 * asynchronous execution and byte-array file attachments.
 *
 * <p>
 * This service is typically used by the Reporting Engine during the delivery
 * phase to send PDF/XLSX reports to the configured recipients via Mailgun.
 * Email delivery runs asynchronously to avoid blocking the report generation
 * pipeline.
 * </p>
 *
 * <p>
 * Responsibilities include:
 * </p>
 * <ul>
 * <li>Sending templated or raw emails</li>
 * <li>Handling TO/CC recipients</li>
 * <li>Attaching generated files (PDF/XLSX) from a CompletableFuture</li>
 * <li>Executing work on a supplied asynchronous Executor</li>
 * <li>Applying per-product Mailgun configuration</li>
 * </ul>
 */
public interface EmailGunService {

	/**
	 * Sends an email asynchronously using Mailgun with a byte-array attachment.
	 *
	 * <p>
	 * The report file is supplied as a {@link CompletableFuture} to allow
	 * non-blocking attachment handling—ensuring that email dispatch will begin only
	 * after the report generation process completes.
	 * </p>
	 *
	 * @param productName the product or module name, used for selecting email
	 *                    templates or configurations.
	 * @param toEmail     list of primary (TO) recipients.
	 * @param ccEmail     list of CC recipients; may be null or empty.
	 * @param subject     the subject line of the email.
	 * @param filename    the name for the attached file (e.g., "Report.pdf").
	 * @param fileFuture  the asynchronous byte-array representing the generated
	 *                    report file.
	 * @param mailconf    configuration object containing Mailgun credentials and
	 *                    settings.
	 * @param taskExecx   executor on which the asynchronous job should run.
	 *
	 * @return a {@link CompletableFuture} that completes when the email has been
	 *         sent.
	 */
	CompletableFuture<Void> sendEmailWithByteAttachmentAsync(String productName, List<String> toEmail,
			List<String> ccEmail, String subject, String filename, CompletableFuture<byte[]> fileFuture,
			MailConfig mailconf, Executor taskExecx,String htmlBody);
}
