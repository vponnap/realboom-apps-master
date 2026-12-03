package com.rider.admin.audit.filter;

import com.rider.admin.audit.context.AuditHttpContext;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class AuditCaptureFilterTest {

    private final AuditCaptureFilter filter = new AuditCaptureFilter();

    @Test
    void exposesRequestMetadataToTheChainAndClearsItAfterwards() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/support/tickets");
        request.addHeader("X-Request-Id", "req-7");
        request.addHeader("User-Agent", "JUnit");
        AtomicReference<AuditHttpContext> seen = new AtomicReference<>();
        FilterChain chain = (req, res) -> {
            AuditHttpContext c = AuditHttpContext.current();
            seen.set(c);
            assertThat(c.getMethod()).isEqualTo("POST");
            assertThat(c.getEndpoint()).isEqualTo("/api/v1/support/tickets");
            assertThat(c.getRequestId()).isEqualTo("req-7");
            assertThat(c.getUserAgent()).isEqualTo("JUnit");
        };

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(seen.get()).isNotNull();
        assertThat(AuditHttpContext.current().getRequestId()).isNull();
    }

    @Test
    void generatesARequestIdWhenAbsentAndSkipsNonApiPaths() throws Exception {
        AtomicReference<String> id = new AtomicReference<>();
        filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/x"), new MockHttpServletResponse(),
                (req, res) -> id.set(AuditHttpContext.current().getRequestId()));
        assertThat(id.get()).isNotBlank();

        AtomicReference<String> skipped = new AtomicReference<>("untouched");
        filter.doFilter(new MockHttpServletRequest("GET", "/actuator/health"), new MockHttpServletResponse(),
                (req, res) -> skipped.set(AuditHttpContext.current().getRequestId()));
        assertThat(skipped.get()).isNull();
    }
}
