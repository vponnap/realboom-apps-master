package com.rider.admin.payment.service;



import com.rider.admin.shared.money.Money;
import java.math.BigDecimal;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.admin.audit.service.AuditService;
import com.rider.admin.integration.payment.PaymentServiceClient;
import com.rider.admin.payment.dto.PaymentSummaryView;
import com.rider.admin.payment.dto.PaymentTransactionView;
import com.rider.admin.payment.dto.PaymentTransitionView;
import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.security.AuthContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The admin payments screen: filters, views, summary maths and refund guards. */
class PaymentAdminServiceTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final AuthContext ADMIN = new AuthContext("admin-1", "FINANCE");

    private PaymentServiceClient client;
    private AuditService audit;
    private PaymentAdminService service;

    @BeforeEach
    void setUp() {
        client = mock(PaymentServiceClient.class);
        audit = mock(AuditService.class);
        service = new PaymentAdminService(client, audit);
    }

    private static JsonNode json(String text) {
        try {
            return JSON.readTree(text);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> listParams() {
        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
        verify(client).list(captor.capture());
        return captor.getValue();
    }

    @Test
    void listClampsPagingBlanksFiltersAndExpandsDatesToUtcDayBounds() {
        when(client.list(any())).thenReturn(json("{\"content\":[{\"paymentId\":\"p1\",\"amount\":50,\"status\":\"PARTIALLY_REFUNDED\","
                + "\"method\":\"CASH\",\"gateway\":null}],\"totalElements\":21,\"totalPages\":3,\"currentPage\":1,\"pageSize\":10}"));

        PageResponse<PaymentTransactionView> page = service.list(" CAPTURED ", " ", "RAZORPAY", "2026-06-01", "2026-06-30", -4, 1000);

        Map<String, Object> params = listParams();
        assertThat(params).containsEntry("page", 0).containsEntry("size", 100).containsEntry("status", "CAPTURED")
                .containsEntry("customerId", null).containsEntry("method", "RAZORPAY")
                .containsEntry("from", "2026-06-01T00:00:00Z").containsEntry("to", "2026-06-30T23:59:59.999999999Z");
        assertThat(page.getTotalElements()).isEqualTo(21);
        assertThat(page.isFirst()).isFalse();
        assertThat(page.isLast()).isFalse();
        PaymentTransactionView view = page.getContent().get(0);
        assertThat(view.gateway()).isEqualTo("CASH");
        assertThat(view.transactionAmount().value()).isEqualByComparingTo("50.0");
        assertThat(view.refundStatus()).isEqualTo("PARTIALLY_REFUNDED");
    }

    @Test
    void listPassesIsoInstantsThroughAndHandlesAnEmptyDownstreamBody() {
        when(client.list(any())).thenReturn(null);

        PageResponse<PaymentTransactionView> page = service.list(null, null, null, "2026-06-01T10:00:00Z", null, 0, 0);

        assertThat(listParams()).containsEntry("from", "2026-06-01T10:00:00Z").containsEntry("size", 1);
        assertThat(page.getContent()).isEmpty();
        assertThat(page.isLast()).isTrue();
        assertThat(page.getPageSize()).isEqualTo(1);
    }

    @Test
    void listRejectsAnInvalidDateWithoutCallingPayments() {
        assertThatThrownBy(() -> service.list(null, null, null, "2026-13-45", null, 0, 10)).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        verify(client, never()).list(any());
    }

    @Test
    void getMapsOnePaymentOrIsNotFound() {
        when(client.get("p1")).thenReturn(json("{\"paymentId\":\"p1\",\"gateway\":\"RAZORPAY\",\"status\":\"CAPTURED\",\"amount\":\"x\"}"));
        PaymentTransactionView v = service.get("p1");
        assertThat(v.gateway()).isEqualTo("RAZORPAY");
        assertThat(v.transactionAmount()).isNull();
        assertThat(v.refundStatus()).isNull();

        when(client.get("none")).thenReturn(null);
        when(client.get("nul")).thenReturn(json("null"));
        for (String id : List.of("none", "nul")) {
            assertThatThrownBy(() -> service.get(id)).isInstanceOfSatisfying(riderException.class,
                    e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        }
    }

    @Test
    void transitionsMirrorToStatusIntoStageName() {
        when(client.transitions("p1")).thenReturn(json("[{\"fromStatus\":\"INITIATED\",\"toStatus\":\"CAPTURED\",\"source\":\"WEBHOOK\","
                + "\"reason\":null,\"transitionedAt\":\"2026-06-01T10:00:00Z\"}]"));
        List<PaymentTransitionView> steps = service.transitions("p1");
        assertThat(steps).singleElement().satisfies(s -> {
            assertThat(s.stageName()).isEqualTo("CAPTURED");
            assertThat(s.fromState()).isEqualTo("INITIATED");
            assertThat(s.reason()).isNull();
        });

        when(client.transitions("p2")).thenReturn(json("{}"));
        assertThat(service.transitions("p2")).isEmpty();
        when(client.transitions("p3")).thenReturn(null);
        assertThat(service.transitions("p3")).isEmpty();
    }

    @Test
    void checkStatusReconcilesAndAudits() {
        when(client.reconcile("p1")).thenReturn(json("{\"paymentId\":\"p1\",\"status\":\"CAPTURED\"}"));
        assertThat(service.checkStatus("p1", ADMIN).status()).isEqualTo("CAPTURED");
        verify(audit).log(eq("admin-1"), eq("FINANCE"), eq("payment.check_status"), eq("Payment"), eq("p1"),
                isNull(), isNull(), eq(true), isNull(), isNull(), isNull());
    }

    @Test
    void summaryAddsUpStatusBucketsAndSuccessRate() {
        when(client.summary(null, null)).thenReturn(json("{\"totalCount\":10,\"countByStatus\":{\"CAPTURED\":3,\"SETTLED\":1,"
                + "\"FAILED\":2,\"CANCELLED\":1,\"EXPIRED\":1,\"INITIATED\":1,\"AUTHORIZED\":1},"
                + "\"byMethod\":[{\"amount\":100.5},{\"amount\":50}],\"capturedAmount\":120,\"refundedAmount\":5}"));

        PaymentSummaryView s = service.summary();

        assertThat(s.totalTransactions()).isEqualTo(10);
        assertThat(s.successCount()).isEqualTo(4);
        assertThat(s.failedCount()).isEqualTo(4);
        assertThat(s.pendingCount()).isEqualTo(2);
        assertThat(s.totalAmount().value()).isEqualByComparingTo("150.5");
        assertThat(s.successAmount().value()).isEqualByComparingTo("120");
        assertThat(s.refundedAmount().value()).isEqualByComparingTo("5");
        assertThat(s.successRate()).isEqualTo(0.4);
    }

    @Test
    void summaryHandlesNoDataAndZeroTotals() {
        when(client.summary(null, null)).thenReturn(null);
        assertThat(service.summary().totalTransactions()).isZero();

        when(client.summary(null, null)).thenReturn(json("{\"totalCount\":0}"));
        assertThat(service.summary().successRate()).isZero();
    }

    @Test
    void refundRejectsNonPositiveAmountsButAllowsFullRefund() {
        for (BigDecimal bad : new BigDecimal[] {BigDecimal.ZERO, new BigDecimal("-5")}) {
            assertThatThrownBy(() -> service.refund("p1", Money.of(bad, "INR"), "r", ADMIN)).isInstanceOfSatisfying(riderException.class,
                    e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        }
        verify(client, never()).refund(any(), any(), any(), any(), any());

        when(client.refund(eq("p1"), isNull(), eq("r"), eq("admin-1"), any())).thenReturn(json("{\"paymentId\":\"p1\",\"status\":\"REFUNDED\"}"));
        PaymentTransactionView v = service.refund("p1", null, "r", ADMIN);
        assertThat(v.refundStatus()).isEqualTo("REFUNDED");
        verify(audit).log(eq("admin-1"), any(), eq("payment.refund"), eq("Payment"), eq("p1"), any(), any(), eq(true), any(), any(), any());
    }
}
