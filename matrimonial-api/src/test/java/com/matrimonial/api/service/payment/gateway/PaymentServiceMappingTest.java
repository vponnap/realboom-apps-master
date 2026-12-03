package com.matrimonial.api.service.payment.gateway;

import com.matrimonial.api.domain.DomainEnums;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** How Rider_PaymentService's answers become this app's status and checkout instructions. */
class PaymentServiceMappingTest {

    @Test
    void moneyReceivedIsSucceededEvenIfLaterRefundedAndUnknownIsPending() {
        for (String paid : new String[] {"CAPTURED", "SETTLED", "REFUNDED", "PARTIALLY_REFUNDED", "REVERSED", "captured"}) {
            assertThat(PaymentServiceMapping.status(paid)).as(paid).isEqualTo(DomainEnums.PaymentStatus.SUCCEEDED);
        }
        assertThat(PaymentServiceMapping.status("FAILED")).isEqualTo(DomainEnums.PaymentStatus.FAILED);
        assertThat(PaymentServiceMapping.status("CANCELLED")).isEqualTo(DomainEnums.PaymentStatus.CANCELLED);
        assertThat(PaymentServiceMapping.status("EXPIRED")).isEqualTo(DomainEnums.PaymentStatus.EXPIRED);
        assertThat(PaymentServiceMapping.status("INITIATED")).isEqualTo(DomainEnums.PaymentStatus.PENDING);
        assertThat(PaymentServiceMapping.status("AUTHORIZED")).isEqualTo(DomainEnums.PaymentStatus.PENDING);
        assertThat(PaymentServiceMapping.status(null)).isEqualTo(DomainEnums.PaymentStatus.PENDING);
    }

    @Test
    void aRazorpayOrderBecomesWidgetParamsAndNothingElseDoes() {
        assertThat(PaymentServiceMapping.clientParams(Map.of("keyId", "rzp", "amountInPaise", 1000L)))
                .containsEntry("keyId", "rzp").containsEntry("amountInPaise", "1000");
        assertThat(PaymentServiceMapping.clientParams(null)).isNull();
        assertThat(PaymentServiceMapping.clientParams(Map.of())).isNull();
    }

    @Test
    void aHostedCheckoutGivesItsTargetAndAFormGivesItsFields() {
        Map<String, Object> form = Map.of("checkoutConfig", Map.of("action", "https://pay.example/_payment", "fields", Map.of("key", "k", "txnid", "t")));

        assertThat(PaymentServiceMapping.redirectUrl(form)).isEqualTo("https://pay.example/_payment");
        assertThat(PaymentServiceMapping.formFields(form)).containsEntry("key", "k").containsEntry("txnid", "t");
        assertThat(PaymentServiceMapping.redirectUrl(Map.of("paymentUrl", "https://pay.example/x"))).isEqualTo("https://pay.example/x");
        assertThat(PaymentServiceMapping.formFields(Map.of("paymentUrl", "https://pay.example/x"))).isNull();
        assertThat(PaymentServiceMapping.redirectUrl(null)).isNull();
    }
}
