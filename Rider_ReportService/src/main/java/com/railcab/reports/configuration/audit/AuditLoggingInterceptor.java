package com.railcab.reports.configuration.audit;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.audit.dto.TraceInfo;
import com.railcab.reports.setup.audit.model.AuditLogEntry;
import com.railcab.reports.setup.audit.service.AuditLogService;
import com.railcab.reports.util.security.SecurityContextUtil;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class AuditLoggingInterceptor implements HandlerInterceptor {

	private static final int MAX_AUDIT_BODY_BYTES = 8192;

	private final AuditLogService auditLogService;

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		// Capture request start time (for latency calculation)
		request.setAttribute(ReportsConstants.AUDIT_START_TIME, System.nanoTime());
		return true; // VERY IMPORTANT
	}

	@Override
	public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
			Exception ex) {
		try {
			String username = SecurityContextUtil.currentUserIdOrDefault(ReportsConstants.ACTOR_SYSTEM);
			AuditLogEntry entry = new AuditLogEntry();
			entry.setUserId(username);
			entry.setAction(request.getMethod());
			entry.setResource(request.getRequestURI());
			entry.setTimestamp(Instant.now());
			entry.setIp(resolveClientIp(request));
			entry.setIsSuccess(response.getStatus() >= 200 && response.getStatus() < 300);
			entry.setObjectClass("global");
			entry.setCollectionId(resolveCollectionId(request));
			entry.setLoggedDateTime(Instant.now());
			TraceInfo trace = new TraceInfo();
			trace.setMethod(request.getMethod());
			trace.setUri(request.getRequestURI());
			trace.setStatus(response.getStatus());
			trace.setPrincipal(username);
			trace.setTimeTaken(resolveTimeTaken(request));
			trace.setRequestHeaders(extractHeaders(request));
			trace.setResponseHeaders(extractHeaders(response));
			entry.setTrace(trace);
			// -------------------- Payloads (Base64 safe) --------------------
			entry.setRequestBody(extractRequestBody(request));
			entry.setResponseBody(extractResponseBody(request, response));
			auditLogService.log(entry);
		} catch (Exception logEx) {
			log.debug(ReportsConstants.LOG_AUDIT_FAILED, logEx);
		}
	}

	private String resolveClientIp(HttpServletRequest request) {
		String forwarded = request.getHeader(ReportsConstants.HEADER_X_FORWARDED_FOR);
		if (StringUtils.hasText(forwarded)) {
			String[] parts = forwarded.split(",");
			if (parts.length > 0 && StringUtils.hasText(parts[0])) {
				return parts[0].trim();
			}
		}
		String realIp = request.getHeader(ReportsConstants.HEADER_X_REAL_IP);
		if (StringUtils.hasText(realIp)) {
			return realIp.trim();
		}
		return request.getRemoteAddr();
	}

	private Map<String, List<String>> extractHeaders(HttpServletRequest request) {
		Map<String, List<String>> headers = new HashMap<>();
		Enumeration<String> headerNames = request.getHeaderNames();
		while (headerNames != null && headerNames.hasMoreElements()) {
			String name = headerNames.nextElement();
			headers.put(name, sanitizeHeaderValues(name, Collections.list(request.getHeaders(name))));
		}
		return headers;
	}

	private Map<String, List<String>> extractHeaders(HttpServletResponse response) {
		Map<String, List<String>> headers = new HashMap<>();
		for (String name : response.getHeaderNames()) {
			headers.put(name, sanitizeHeaderValues(name, new ArrayList<>(response.getHeaders(name))));
		}
		return headers;
	}

	private Double resolveTimeTaken(HttpServletRequest request) {
		Object start = request.getAttribute(ReportsConstants.AUDIT_START_TIME);
		if (start instanceof Long) {
			return (System.nanoTime() - (Long) start) / 1_000_000_000.0;
		}
		return null;
	}

	private String resolveCollectionId(HttpServletRequest request) {
		return request.getHeader("X-Collection-Id");
	}

	/** Paths whose bodies are never stored in the access audit trail (see {@link AuditBodyExclusions}). */
	private static boolean isSensitivePath(String uri) {
		return uri != null && AuditBodyExclusions.PATH_FRAGMENTS.stream().anyMatch(uri::contains);
	}

	private String extractRequestBody(HttpServletRequest request) {
		if (isSensitivePath(request.getRequestURI())) {
			return null;
		}
		String contentType = request.getContentType();
		if (contentType != null && contentType.toLowerCase().contains("multipart")) {
			return null;
		}
		if (request instanceof ContentCachingRequestWrapper wrapper) {
			byte[] content = wrapper.getContentAsByteArray();
			if (content.length > 0) {
				return Base64.getEncoder().encodeToString(limitAuditBody(content));
			}
		}
		return null;
	}

	private String extractResponseBody(HttpServletRequest request, HttpServletResponse response) {
		if (isSensitivePath(request.getRequestURI())) {
			return null;
		}
		String contentType = response.getContentType();
		if (contentType != null && contentType.toLowerCase().contains(ReportsConstants.CONTENT_TYPE_OCTET_STREAM)) {
			return null;
		}
		if (response instanceof ContentCachingResponseWrapper wrapper) {
			byte[] content = wrapper.getContentAsByteArray();
			if (content.length > 0) {
				return Base64.getEncoder().encodeToString(limitAuditBody(content));
			}
		}
		return null;
	}

	private List<String> sanitizeHeaderValues(String headerName, List<String> values) {
		if (isSensitiveHeader(headerName)) {
			return List.of("***");
		}
		return values;
	}

	private boolean isSensitiveHeader(String headerName) {
		if (headerName == null) {
			return false;
		}
		String normalized = headerName.toLowerCase();
		return normalized.equals("authorization")
				|| normalized.equals("cookie")
				|| normalized.equals("set-cookie")
				|| normalized.contains("token")
				|| normalized.contains("secret")
				|| normalized.contains("key");
	}

	private byte[] limitAuditBody(byte[] content) {
		if (content.length <= MAX_AUDIT_BODY_BYTES) {
			return content;
		}
		byte[] limited = new byte[MAX_AUDIT_BODY_BYTES];
		System.arraycopy(content, 0, limited, 0, MAX_AUDIT_BODY_BYTES);
		return limited;
	}
}
