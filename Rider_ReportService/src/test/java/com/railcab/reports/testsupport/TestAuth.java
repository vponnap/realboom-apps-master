package com.railcab.reports.testsupport;

import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.railcab.reports.security.ReportsPrincipal;

/** Test helper that signs a {@link ReportsPrincipal} in for the current thread and signs it out again. */
public final class TestAuth {

    private TestAuth() {
    }

    /** Signs in a plain (non-elevated) user of the given organization. */
    public static void login(String userId, String tenantId) {
        login(new ReportsPrincipal(userId, null, List.of(), tenantId, false));
    }

    /** Signs in the given principal. */
    public static void login(ReportsPrincipal principal) {
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    /** Clears the security context. */
    public static void clear() {
        SecurityContextHolder.clearContext();
    }
}
