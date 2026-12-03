package com.rider.admin.payment.service;



import com.rider.admin.shared.money.Money;
import java.math.BigDecimal;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.admin.audit.service.AuditService;
import com.rider.admin.integration.payment.PaymentServiceClient;
import com.rider.admin.shared.security.AuthContext;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The admin refund always reaches PaymentService with an idempotency key. */
class PaymentAdminServiceRefundKeyTest {

    private final PaymentServiceClient client = mock(PaymentServiceClient.class);
    private final PaymentAdminService service = new PaymentAdminService(client, mock(AuditService.class));
    private final AuthContext admin = new AuthContext("admin-1", "ADMIN");

    private String sentKey() {
        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(client).refund(eq("pay-1"), any(), any(), eq("admin-1"), key.capture());
        return key.getValue();
    }

    private void stubOk() {
        when(client.refund(anyString(), any(), any(), anyString(), anyString()))
                .thenReturn(new ObjectMapper().createObjectNode().put("status", "REFUNDED"));
    }

    @Test
    void clientSuppliedKey_isForwardedUnchanged() {
        stubOk();

        service.refund("pay-1", Money.of(new BigDecimal("10.0"), "INR"), "r", "  click-42 ", admin);

        assertThat(sentKey()).isEqualTo("click-42");
    }

    @Test
    void withoutAKey_aUuidBasedKeyIsGenerated() {
        stubOk();

        service.refund("pay-1", Money.of(new BigDecimal("10.0"), "INR"), "r", admin);

        assertThat(sentKey()).startsWith("adm-").hasSizeGreaterThan(10);
    }
}
