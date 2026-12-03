package com.railcab.reports.configuration.audit;

import java.util.List;

/**
 * Request paths whose request and response bodies the access audit ({@link AuditLoggingInterceptor}) never stores;
 * method, path, status, user and headers are still recorded.
 */
public final class AuditBodyExclusions {

    /**
     * Path fragments:
     * <ul>
     * <li>{@code /helper}, {@code /system-configuration}: bodies carry (encrypted) secrets or key material;</li>
     * <li>{@code /template-config/html/}: HTML-template bodies and preview sample data may embed personal data (a
     * signature image, sample names); template changes are recorded in the domain audit trail with a content hash and
     * size instead.</li>
     * </ul>
     */
    public static final List<String> PATH_FRAGMENTS = List.of("/helper", "/system-configuration",
            "/template-config/html/");

    private AuditBodyExclusions() {
    }
}
