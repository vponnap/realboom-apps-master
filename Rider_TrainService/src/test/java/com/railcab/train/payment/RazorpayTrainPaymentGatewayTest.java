package com.railcab.train.payment;

import com.railcab.train.common.TrainException;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RazorpayTrainPaymentGatewayTest {

    private static String hmac(String secret, String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void rupeesToPaiseIsExact() {
        assertThat(RazorpayTrainPaymentGateway.toPaise(new BigDecimal("1055.68"))).isEqualTo(105568L);
        assertThat(RazorpayTrainPaymentGateway.toPaise(new BigDecimal("1"))).isEqualTo(100L);
        assertThat(RazorpayTrainPaymentGateway.toPaise(new BigDecimal("0.005"))).isEqualTo(1L); // HALF_UP at 2 decimals
        assertThat(RazorpayTrainPaymentGateway.toPaise(new BigDecimal("19.999"))).isEqualTo(2000L);
    }

    @Test
    void invalidAmountsAreRejected() {
        assertThatThrownBy(() -> RazorpayTrainPaymentGateway.toPaise(null)).isInstanceOf(TrainException.class);
        assertThatThrownBy(() -> RazorpayTrainPaymentGateway.toPaise(BigDecimal.ZERO)).isInstanceOf(TrainException.class);
        assertThatThrownBy(() -> RazorpayTrainPaymentGateway.toPaise(new BigDecimal("-5"))).isInstanceOf(TrainException.class);
        assertThatThrownBy(() -> RazorpayTrainPaymentGateway.toPaise(new BigDecimal("1E+30"))).isInstanceOf(TrainException.class);
    }

    @Test
    void paiseToRupeesHasTwoDecimals() {
        assertThat(RazorpayTrainPaymentGateway.fromPaise(105568L)).isEqualTo(new BigDecimal("1055.68"));
        assertThat(RazorpayTrainPaymentGateway.fromPaise(5L)).isEqualTo(new BigDecimal("0.05"));
        assertThat(RazorpayTrainPaymentGateway.fromPaise(100L).scale()).isEqualTo(2);
    }

    @Test
    void checkoutSignatureVerification() throws Exception {
        RazorpayTrainPaymentGateway gateway = new RazorpayTrainPaymentGateway("rzp_test_key", "s3cret", CircuitBreakerRegistry.ofDefaults());
        String good = hmac("s3cret", "order_1|pay_1");

        assertThat(gateway.verifyCheckoutSignature("order_1", "pay_1", good)).isTrue();
        assertThat(gateway.verifyCheckoutSignature("order_1", "pay_1", good.toUpperCase())).isTrue();
        assertThat(gateway.verifyCheckoutSignature("order_2", "pay_1", good)).isFalse();
        assertThat(gateway.verifyCheckoutSignature("order_1", "pay_2", good)).isFalse();
        assertThat(gateway.verifyCheckoutSignature("order_1", "pay_1", "deadbeef")).isFalse();
        assertThat(gateway.verifyCheckoutSignature("order_1", "pay_1", null)).isFalse();
        assertThat(gateway.verifyCheckoutSignature(null, "pay_1", good)).isFalse();
        assertThat(gateway.publicKeyId()).isEqualTo("rzp_test_key");
    }

    @Test
    void signatureCheckFailsClosedWithoutASecret() throws Exception {
        RazorpayTrainPaymentGateway gateway = new RazorpayTrainPaymentGateway("", "", CircuitBreakerRegistry.ofDefaults());
        assertThat(gateway.verifyCheckoutSignature("order_1", "pay_1", hmac("x", "order_1|pay_1"))).isFalse();
    }

    @Test
    void callsFailWith502WhenNotConfigured() {
        RazorpayTrainPaymentGateway gateway = new RazorpayTrainPaymentGateway("", "", CircuitBreakerRegistry.ofDefaults());
        assertThatThrownBy(() -> gateway.createOrder("r", new BigDecimal("10.00"), Map.of()))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus().value()).isEqualTo(502));
        assertThatThrownBy(() -> gateway.fetchPayment("pay_1"))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus().value()).isEqualTo(502));
        assertThatThrownBy(() -> gateway.refund("pay_1", new BigDecimal("10.00"), "ref-1"))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus().value()).isEqualTo(502));
        gateway.shutdown();
    }

    @Test
    void refundReferenceIsReadFromNotesThenReceipt() {
        JSONObject withNotes = new JSONObject("{\"id\":\"rfnd_1\",\"notes\":{\"refundReference\":\"ref-1\"},\"receipt\":\"other\"}");
        JSONObject emptyNotes = new JSONObject("{\"id\":\"rfnd_2\",\"notes\":[],\"receipt\":\"ref-2\"}");
        JSONObject none = new JSONObject("{\"id\":\"rfnd_3\",\"notes\":[]}");

        assertThat(RazorpayTrainPaymentGateway.referenceOf(withNotes)).isEqualTo("ref-1");
        assertThat(RazorpayTrainPaymentGateway.referenceOf(emptyNotes)).isEqualTo("ref-2");
        assertThat(RazorpayTrainPaymentGateway.referenceOf(none)).isNull();
    }
}
