package com.railcab.reports.notification.email.smtp;

import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Executor;

import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.notification.model.MailConfig;
import com.railcab.reports.notification.email.smtp.SMTPService;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.util.ByteArrayDataSource;
import lombok.extern.slf4j.Slf4j;

@Service(ReportsConstants.SERVICE_SMTP_EMAIL)
@Slf4j
public class SMTPServiceImpl implements SMTPService {
	public SMTPServiceImpl() {
	}

	private String smtpKey(MailConfig cfg) {
		return String.join(ReportsConstants.REPORT_TRACKER_KEY_SEPARATOR, cfg.getHost(),
				String.valueOf(cfg.getPort()), cfg.getUsername());
	}

	// Cache SMTP senders per username to avoid repeated AUTH LOGIN
	private final ConcurrentMap<String, JavaMailSender> senderCache = new ConcurrentHashMap<>();

	// Build JavaMailSender (called only once per username)
	private JavaMailSender buildSender(MailConfig cfg) {
		JavaMailSenderImpl sender = new JavaMailSenderImpl();
		sender.setHost(cfg.getHost());
		sender.setPort(cfg.getPort());
		sender.setUsername(cfg.getUsername());
		sender.setPassword(cfg.getPassword());
		Properties props = sender.getJavaMailProperties();
		props.put(ReportsConstants.SMTP_TRANSPORT_PROTOCOL_KEY, ReportsConstants.SMTP_TRANSPORT_PROTOCOL_VALUE);
		props.put(ReportsConstants.SMTP_AUTH_KEY, String.valueOf(cfg.isAuth()));
		props.put(ReportsConstants.SMTP_STARTTLS_ENABLE_KEY, String.valueOf(cfg.isStartTls()));
		props.put(ReportsConstants.SMTP_STARTTLS_REQUIRED_KEY, ReportsConstants.TRUE);
		props.put(ReportsConstants.SMTP_SSL_ENABLE_KEY, String.valueOf(cfg.isSsl()));
		props.put(ReportsConstants.SMTP_SSL_TRUST_KEY, cfg.getHost());
		// Timeouts
		props.put(ReportsConstants.SMTP_CONNECTION_TIMEOUT_KEY, ReportsConstants.SMTP_TIMEOUT_10_SEC);
		props.put(ReportsConstants.SMTP_TIMEOUT_KEY, ReportsConstants.SMTP_TIMEOUT_10_SEC);
		props.put(ReportsConstants.SMTP_WRITE_TIMEOUT_KEY, ReportsConstants.SMTP_TIMEOUT_10_SEC);
		// DEBUG ONLY when troubleshooting
		props.put(ReportsConstants.SMTP_DEBUG_KEY, ReportsConstants.FALSE);
		return sender;
	}

	// Reuse JavaMailSender per SMTP account.
	private JavaMailSender getOrCreateSender(MailConfig cfg) {
		return senderCache.computeIfAbsent(smtpKey(cfg), k -> buildSender(cfg));
	}

	// Sanitizes filename for attachments.
	private static String sanitizeFilename(String name) {
		String base = Paths.get(name).getFileName().toString();
		base = base.replaceAll(ReportsConstants.FILENAME_CONTROL_CHARS_REGEX, ReportsConstants.EMPTY_STRING);
		base = base.trim().replaceAll(ReportsConstants.MULTIPLE_SPACES_REGEX, ReportsConstants.SINGLE_SPACE);
		return base.isEmpty() ? ReportsConstants.DEFAULT_ATTACHMENT_NAME : base;
	}

	// Sends email asynchronously with optional attachment.
	@CircuitBreaker(name = ReportsConstants.CB_SMTP, fallbackMethod = "sendEmailAsyncFallback")
	@TimeLimiter(name = ReportsConstants.TL_SMTP)
	public CompletableFuture<Void> sendEmailAsync(String productName, List<String> toEmail, List<String> ccEmail,
			String subject, String filename, CompletableFuture<byte[]> fileFuture, String contentType,
			MailConfig mailconf, Executor taskExecx,String htmlBody) {
		Objects.requireNonNull(productName, ReportsConstants.ERROR_PRODUCT_NULL);
		Objects.requireNonNull(fileFuture, ReportsConstants.ERROR_FILE_FUTURE_NULL);
		Objects.requireNonNull(filename, ReportsConstants.ERROR_FILENAME_NULL);
		JavaMailSender sender = getOrCreateSender(mailconf);
		// ---- LOG SMTP CONFIG ----
		log.info(ReportsConstants.LOG_SMTP_CONFIG, mailconf.getHost(), mailconf.getPort(), mailconf.getUsername(),
				mailconf.getFromEmail(), mailconf.isAuth(), mailconf.isStartTls(), mailconf.isSsl());
		log.info(ReportsConstants.LOG_SMTP_PREPARE_ASYNC, productName, subject, filename);
		return fileFuture.thenAcceptAsync(bytes -> {
			try {
				log.info(ReportsConstants.LOG_SMTP_ASYNC_STARTED, productName, bytes == null ? 0 : bytes.length);
				String safeSubject = subject != null ? subject : ReportsConstants.EMPTY_STRING;
				String safeFilename = sanitizeFilename(filename);
				String ct = (contentType == null || contentType.isBlank()) ? guessContentTypeFromName(safeFilename)
						: contentType;
				String[] toArr = toEmail == null ? new String[0]
						: toEmail.stream().filter(s -> s != null && !s.isBlank()).toArray(String[]::new);
				String[] ccArr = ccEmail == null ? new String[0]
						: ccEmail.stream().filter(s -> s != null && !s.isBlank()).toArray(String[]::new);
				log.info(ReportsConstants.LOG_SMTP_TO_RECIPIENTS, Arrays.toString(toArr));
				log.info(ReportsConstants.LOG_SMTP_CC_RECIPIENTS, Arrays.toString(ccArr));
				if (toArr.length == 0) {
					throw new MessagingException(ReportsConstants.ERROR_NO_TO_RECIPIENTS);
				}
				MimeMessage msg = sender.createMimeMessage();
				MimeMessageHelper helper = new MimeMessageHelper(msg, true, ReportsConstants.UTF_8);
				helper.setValidateAddresses(true);
				String from = mailconf.getFromEmail();
				if (from == null || from.isBlank()) {
					from = mailconf.getUsername();
				}
				if (from == null || from.isBlank()) {
					throw new MessagingException(ReportsConstants.ERROR_FROM_EMAIL_MISSING);
				}
				log.info(ReportsConstants.LOG_SMTP_FROM_ADDRESS, from);
				helper.setFrom(from);
				helper.setTo(toArr);
				helper.setText(htmlBody, true);
				if (ccArr.length > 0) {
					helper.setCc(ccArr);
				}
				helper.setSubject(safeSubject);
//				helper.setText(ReportsConstants.EMPTY_STRING, false);
				if (bytes != null && bytes.length > 0) {
					ByteArrayDataSource ds = new ByteArrayDataSource(bytes, ct);
					helper.addAttachment(safeFilename, ds);
				}
				log.info(ReportsConstants.LOG_SMTP_SENDING);
				sender.send(msg);
				log.info(ReportsConstants.LOG_SMTP_SENT_SUCCESS_DETAIL, productName, safeSubject, safeFilename,
						bytes == null ? 0 : bytes.length);
			} catch (MailAuthenticationException e) {
				log.error(ReportsConstants.LOG_SMTP_AUTH_FAILED_DETAIL, mailconf.getUsername(), e.getMessage(), e);
				throw new CompletionException(e);
			} catch (Exception e) {
				log.error(ReportsConstants.LOG_SMTP_SEND_FAILED_DETAIL, e.getMessage(), e);
				throw new CompletionException(e);
			}
		}, taskExecx);
	}

	/* ---------------- Helper Methods ---------------- */

	private static String guessContentTypeFromName(String filename) {
		String lower = filename.toLowerCase();
		if (lower.endsWith(ReportsConstants.CSV_EXTENSION))
			return ReportsConstants.CONTENT_TYPE_TEXT_CSV_UTF8;
		if (lower.endsWith(ReportsConstants.XLSX_EXTENSION))
			return ReportsConstants.CONTENT_TYPE_XLSX;
		if (lower.endsWith(ReportsConstants.PDF_EXTENSION))
			return ReportsConstants.CONTENT_TYPE_PDF;
		if (lower.endsWith(ReportsConstants.TXT_EXTENSION))
			return ReportsConstants.CONTENT_TYPE_TEXT_PLAIN_UTF8;
		return ReportsConstants.APPLICATION_OCTET_STREAM;
	}

	private CompletableFuture<Void> sendEmailAsyncFallback(String productName, List<String> toEmail, List<String> ccEmail,
			String subject, String filename, CompletableFuture<byte[]> fileFuture, String contentType,
			MailConfig mailconf, Executor taskExecx, String htmlBody, Throwable ex) {
		return CompletableFuture.failedFuture(
				new CompletionException("SMTP delivery failed via resilience fallback for file: " + filename, ex));
	}
}
