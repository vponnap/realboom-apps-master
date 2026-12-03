package com.railcab.reports.configuration.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.util.ContentCachingRequestWrapper;

import com.railcab.reports.setup.audit.model.AuditLogEntry;
import com.railcab.reports.setup.audit.service.AuditLogService;

/** The access audit keeps request bodies, except for paths whose bodies must not be stored (HTML templates among them). */
class AuditLoggingInterceptorBodyTest {

    private AuditLogEntry audit(String uri) throws Exception {
        AuditLogService service = mock(AuditLogService.class);
        AuditLoggingInterceptor interceptor = new AuditLoggingInterceptor(service);
        MockHttpServletRequest raw = new MockHttpServletRequest("POST", uri);
        raw.setContentType("application/json");
        raw.setContent("{\"requestObject\":{\"htmlBody\":\"<p>Asha</p>\"}}".getBytes(StandardCharsets.UTF_8));
        ContentCachingRequestWrapper request = new ContentCachingRequestWrapper(raw);
        request.getInputStream().readAllBytes();
        interceptor.preHandle(request, new MockHttpServletResponse(), null);
        interceptor.afterCompletion(request, new MockHttpServletResponse(), null, null);
        ArgumentCaptor<AuditLogEntry> captor = ArgumentCaptor.forClass(AuditLogEntry.class);
        verify(service).log(captor.capture());
        return captor.getValue();
    }

    @Test
    void htmlTemplateBodiesAreNotStoredButTheCallIs() throws Exception {
        AuditLogEntry entry = audit("/api/v1/reports/template-config/html/create");

        assertThat(entry.getResource()).isEqualTo("/api/v1/reports/template-config/html/create");
        assertThat(entry.getRequestBody()).isNull();
    }

    @Test
    void otherBodiesAreStillStored() throws Exception {
        assertThat(audit("/api/v1/reports/template-config/create").getRequestBody()).isNotNull();
        assertThat(AuditBodyExclusions.PATH_FRAGMENTS).contains("/helper", "/system-configuration");
    }
}
