package com.railcab.train.reportjob;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.common.CommonRequestMapper;
import com.railcab.train.common.CommonRequestObject;
import com.railcab.train.common.CommonResponseObject;
import com.railcab.train.common.RequestValidationException;
import com.railcab.train.reportjob.dto.ReportJobDownload;
import com.railcab.train.reportjob.dto.ReportJobItem;
import com.railcab.train.reportjob.dto.SubmitReportJobRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ReportJobControllerTest {

    private final ReportJobUseCase jobs = mock(ReportJobUseCase.class);
    private ReportJobController controller;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        controller = new ReportJobController(jobs, new CommonRequestMapper(new ObjectMapper(), validator));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("admin-1", "n/a", List.of()));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/train/admin/reports/jobs");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    private static CommonRequestObject body(Map<String, Object> fields) {
        CommonRequestObject body = new CommonRequestObject();
        body.setRequestObject(fields);
        return body;
    }

    private static ReportJobItem item(long id) {
        return new ReportJobItem(id, "tdr", "csv", "QUEUED", "2026-09-01", "2026-09-30", "monthly", null, null, null,
                null, null, null, null);
    }

    @Test
    void submitAnswers202WithALocationAndTheCallersId() {
        when(jobs.submit(any(SubmitReportJobRequest.class), eq("admin-1"))).thenReturn(item(12));

        ResponseEntity<CommonResponseObject> response =
                controller.submit(body(Map.of("kind", "tdr", "from_date", "2026-09-01", "to_date", "2026-09-30")));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(response.getHeaders().getLocation()).hasToString("http://localhost/api/v1/train/admin/reports/jobs/12");
        assertThat(response.getBody().getSuccess()).isTrue();
    }

    @Test
    void aBadDateOrMissingKindIsRejectedBeforeTheUseCase() {
        assertThatThrownBy(() -> controller.submit(body(Map.of("kind", "tdr", "from_date", "01/09/2026"))))
                .isInstanceOf(RequestValidationException.class);
        assertThatThrownBy(() -> controller.submit(body(Map.of("format", "csv"))))
                .isInstanceOf(RequestValidationException.class);
        verifyNoInteractions(jobs);
    }

    @Test
    void downloadStreamsTheFileWithItsNameAndType() {
        when(jobs.download(5, "admin-1")).thenReturn(new ReportJobDownload("r.csv", "text/csv; charset=utf-8", new byte[]{65}));

        ResponseEntity<byte[]> response = controller.download(5);

        assertThat(response.getBody()).containsExactly(65);
        assertThat(response.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION)).isEqualTo("attachment; filename=\"r.csv\"");
        assertThat(response.getHeaders().getContentType()).hasToString("text/csv;charset=utf-8");
    }

    @Test
    void listClampsPagingAndScopesToTheCaller() {
        controller.list(0, 5000);
        verify(jobs).list("admin-1", 1, 100);
    }
}
