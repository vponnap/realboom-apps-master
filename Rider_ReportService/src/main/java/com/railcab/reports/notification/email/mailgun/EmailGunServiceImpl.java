package com.railcab.reports.notification.email.mailgun;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Service;

import com.mashape.unirest.http.Unirest;
import com.mashape.unirest.request.body.MultipartBody;
import com.railcab.reports.configuration.database.ConnectionPoolManager;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.notification.exception.MailSendFailedException;
import com.railcab.reports.notification.model.MailConfig;
import com.railcab.reports.notification.email.mailgun.EmailGunService;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import jakarta.annotation.PreDestroy;
import jakarta.mail.MessagingException;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service(ReportsConstants.SERVICE_MAILGUN_EMAIL)
public class EmailGunServiceImpl implements EmailGunService {

	private final ConnectionPoolManager poolManager;

	public EmailGunServiceImpl(ConnectionPoolManager poolManager) {
		this.poolManager = poolManager;
	}

	private MailgunBaseConfig getOrCreateBaseConfig(String productName, MailConfig mailconf) {
		String key = ReportsConstants.MAILGUN_POOL_KEY_PREFIX + productName;

		return poolManager.getOrCreate(key, () -> {
			log.info(ReportsConstants.LOG_MAILGUN_POOL_CREATE, productName);
			return new MailgunBaseConfig(mailconf.getUrl(), mailconf.getUsername(), mailconf.getPassword(),
					mailconf.getFromEmail());
		});
	}

	private static final class MailgunBaseConfig {
		final String url;
		final String username;
		final String password;
		final String from;

		MailgunBaseConfig(String url, String username, String password, String from) {
			this.url = url;
			this.username = username;
			this.password = password;
			this.from = from;
		}
	}

	static {
		Unirest.setTimeouts(ReportsConstants.UNIREST_CONNECT_TIMEOUT_MS, ReportsConstants.UNIREST_READ_TIMEOUT_MS);
		log.info(ReportsConstants.LOG_UNIREST_TIMEOUTS);
	}

	private MultipartBody baseMailgunRequest(String productName, List<String> toEmail, List<String> ccEmail,
			String subject, MailConfig mailconf) throws MessagingException {

		log.info(ReportsConstants.LOG_MAILGUN_BUILD_REQUEST, productName, subject);
		try {
			MailgunBaseConfig cfg = getOrCreateBaseConfig(productName, mailconf);
			return Unirest.post(cfg.url).basicAuth(cfg.username, cfg.password)
					.field(ReportsConstants.FIELD_FROM, cfg.from)
					.field(ReportsConstants.FIELD_TO, toEmail == null ? Collections.emptyList() : toEmail)
					.field(ReportsConstants.FIELD_CC, ccEmail == null ? Collections.emptyList() : ccEmail)
					.field(ReportsConstants.FIELD_SUBJECT,
							subject == null ? ReportsConstants.EMPTY_STRING : subject);
		} catch (Exception e) {
			log.error(ReportsConstants.LOG_MAILGUN_BUILD_REQUEST_FAILED, productName, e);
			if (e instanceof MessagingException me)
				throw me;
			throw new MessagingException(ReportsConstants.ERROR_BUILD_REQUEST, e);
		}
	}

	@Override
	@CircuitBreaker(name = ReportsConstants.CB_MAILGUN, fallbackMethod = "sendEmailWithByteAttachmentAsyncFallback")
	@TimeLimiter(name = ReportsConstants.TL_MAILGUN)
	public CompletableFuture<Void> sendEmailWithByteAttachmentAsync(String productName, List<String> toEmail,
			List<String> ccEmail, String subject, String filename, CompletableFuture<byte[]> fileFuture,
			MailConfig mailconf, Executor taskExecx,String htmlBody) {
		log.info(ReportsConstants.LOG_MAILGUN_SCHEDULE_ATTACHMENT, productName);
		Objects.requireNonNull(productName, ReportsConstants.ERROR_PRODUCT_NULL);
		if (fileFuture == null) {
			return CompletableFuture.runAsync(() -> {
				try {
					MultipartBody req = baseMailgunRequest(productName, toEmail, ccEmail, subject, mailconf);
					req.field(ReportsConstants.FIELD_TEXT, ReportsConstants.DEFAULT_MAIL_TEXT);
					var response = req.asString();
					if (response.getStatus() < 200 || response.getStatus() >= 300) {
						throw new MailSendFailedException(ReportsConstants.ERR_MAILGUN_STATUS_PREFIX
								+ response.getStatus() + ReportsConstants.ERR_MAILGUN_STATUS_BODY
								+ response.getBody());
					}
				} catch (Exception e) {
					log.error(ReportsConstants.LOG_MAILGUN_SEND_NO_ATTACHMENT_FAILED, productName, e.getMessage());
					throw new CompletionException(e);
				}
			}, taskExecx).orTimeout(ReportsConstants.ASYNC_TIMEOUT_DURATION, TimeUnit.MINUTES);
		}
		return fileFuture.thenAcceptAsync(bytes -> {
			try {
				MultipartBody req = baseMailgunRequest(productName, toEmail, ccEmail, subject, mailconf);
				// Always send text fallback
				req.field(ReportsConstants.FIELD_TEXT, ReportsConstants.DEFAULT_MAIL_TEXT);
				// Send HTML if present
				if (htmlBody != null && !htmlBody.isBlank()) {
					req.field(ReportsConstants.FIELD_HTML, htmlBody);
				}
				if (bytes != null && bytes.length > 0) {
					req.field(ReportsConstants.FIELD_ATTACHMENT, new ByteArrayInputStream(bytes), filename);
				} else {
					log.warn(ReportsConstants.LOG_MAILGUN_ATTACHMENT_EMPTY, productName);
				}
				var response = req.asString();
				if (response.getStatus() < 200 || response.getStatus() >= 300) {
					throw new MailSendFailedException(ReportsConstants.ERR_MAILGUN_STATUS_PREFIX + response.getStatus()
							+ ReportsConstants.ERR_MAILGUN_STATUS_BODY + response.getBody());
				}
			} catch (Exception e) {
				log.error(ReportsConstants.LOG_SEND_EMAIL_FAILED, productName, e.getMessage(), e);
				throw new CompletionException(e);
			}
		}, taskExecx).orTimeout(ReportsConstants.ASYNC_TIMEOUT_DURATION, TimeUnit.MINUTES).exceptionally(ex -> {
			log.error(ReportsConstants.LOG_ASYNC_ERROR, productName, ex.getMessage(), ex);
			throw new CompletionException(ex);
		});
	}

	@PreDestroy
	public void shutdown() throws IOException {
		Unirest.shutdown();
	}

	private CompletableFuture<Void> sendEmailWithByteAttachmentAsyncFallback(String productName, List<String> toEmail,
			List<String> ccEmail, String subject, String filename, CompletableFuture<byte[]> fileFuture,
			MailConfig mailconf, Executor taskExecx, String htmlBody, Throwable ex) {
		return CompletableFuture.failedFuture(
				new CompletionException("Mailgun delivery failed via resilience fallback for file: " + filename, ex));
	}

}
