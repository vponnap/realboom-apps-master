package com.rider.admin.audit.context;

import lombok.Data;
import org.springframework.web.util.ContentCachingRequestWrapper;

/**
 * Per-request HTTP metadata captured by AuditCaptureFilter and read by AuditService.log().
 * Stored in a ThreadLocal so it crosses the filter → security → controller → service call chain
 * without needing to thread it through every method signature.
 */
@Data
public class AuditHttpContext {

    private static final ThreadLocal<AuditHttpContext> HOLDER = new ThreadLocal<>();

    private String method;
    private String endpoint;
    private String requestId;
    private String userAgent;
    private ContentCachingRequestWrapper requestWrapper;

    private AuditHttpContext() {}

    public static AuditHttpContext current() {
        AuditHttpContext ctx = HOLDER.get();
        if (ctx == null) {
            ctx = new AuditHttpContext();
            HOLDER.set(ctx);
        }
        return ctx;
    }

    public static void clear() {
        HOLDER.remove();
    }
}
