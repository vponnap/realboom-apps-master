package com.rider.admin.shared.money;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.admin.fare.model.FareConfig;
import com.rider.admin.support.model.RefundRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Money stage 3: every amount on the wire is {code, value}; requests may still send the legacy bare number. */
class MoneyTest {

    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();

    @AfterEach
    void restoreDefault() {
        MoneyDefaults.use(MoneyConstants.DEFAULT_CURRENCY);
    }

    @Test
    void ofNormalisesTheCodeAndRoundsToTheCurrencyScale() {
        assertThat(Money.of(new BigDecimal("150.005"), " inr ")).isEqualTo(new Money("INR", new BigDecimal("150.01")));
        assertThat(Money.of(new BigDecimal("150.5"), "JPY")).isEqualTo(new Money("JPY", new BigDecimal("151")));
        assertThat(Money.of(new BigDecimal("1.2345"), "KWD").value()).isEqualTo(new BigDecimal("1.235"));
        assertThat(Money.ofNullable(null, "INR")).isNull();
        assertThat(Money.valueOf(null)).isNull();
        assertThat(Money.codeOf(null)).isNull();
        assertThatThrownBy(() -> Money.of(BigDecimal.ONE, "XYZ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.of(BigDecimal.ONE, "rupees")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.of(null, "INR")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void writesTheObjectAndReadsBothShapes() throws Exception {
        assertThat(json.writeValueAsString(Money.of(new BigDecimal("150"), "INR"))).isEqualTo("{\"code\":\"INR\",\"value\":150.00}");

        assertThat(json.readValue("{\"code\":\"usd\",\"value\":\"12.5\"}", Money.class)).isEqualTo(new Money("USD", new BigDecimal("12.50")));
        assertThat(json.readValue("{\"value\":12.5}", Money.class)).isEqualTo(new Money("INR", new BigDecimal("12.50")));
        assertThat(json.readValue("99.9", Money.class)).isEqualTo(new Money("INR", new BigDecimal("99.90")));
        assertThat(json.readValue("\"99.9\"", Money.class)).isEqualTo(new Money("INR", new BigDecimal("99.90")));
        assertThat(json.readValue("null", Money.class)).isNull();

        MoneyDefaults.use("AED");
        assertThat(json.readValue("10", Money.class)).isEqualTo(new Money("AED", new BigDecimal("10.00")));
    }

    @Test
    void anInvalidCodeOrTooManyDecimalsIsRejected() {
        assertThatThrownBy(() -> json.readValue("{\"code\":\"XYZ\",\"value\":1}", Money.class)).isInstanceOf(JsonMappingException.class);
        assertThatThrownBy(() -> json.readValue("{\"code\":\"INR\",\"value\":1.001}", Money.class)).isInstanceOf(JsonMappingException.class);
        assertThatThrownBy(() -> json.readValue("{\"code\":\"JPY\",\"value\":1.5}", Money.class)).isInstanceOf(JsonMappingException.class);
        assertThatThrownBy(() -> json.readValue("\"abc\"", Money.class)).isInstanceOf(JsonMappingException.class);
    }

    @Test
    void readingOtherServicesIsLenientAndBodyMapsAcceptBothShapes() throws Exception {
        var node = json.readTree("{\"a\":{\"code\":\"INR\",\"value\":10.555},\"b\":7,\"c\":\"x\"}");
        assertThat(MoneyJson.read(node, "a", "INR")).isEqualTo(new Money("INR", new BigDecimal("10.56")));
        assertThat(MoneyJson.read(node, "b", "INR")).isEqualTo(new Money("INR", new BigDecimal("7.00")));
        assertThat(MoneyJson.read(node, "c", "INR")).isNull();
        assertThat(MoneyJson.read(node, "missing", "INR")).isNull();
        assertThat(MoneyJson.value(node, "a")).isEqualByComparingTo("10.555");
        assertThat(Amounts.of(node, "a")).isEqualByComparingTo("10.555");

        assertThat(MoneyJson.fromBody(Map.of("code", "USD", "value", 5), "INR")).isEqualTo(new Money("USD", new BigDecimal("5.00")));
        assertThat(MoneyJson.fromBody(12.5d, "INR")).isEqualTo(new Money("INR", new BigDecimal("12.50")));
        assertThat(MoneyJson.fromBody(null, "INR")).isNull();
        assertThatThrownBy(() -> MoneyJson.fromBody("abc", "INR")).isInstanceOf(IllegalArgumentException.class);
        assertThat(Amounts.of(Money.of(BigDecimal.TEN, "INR"))).isEqualByComparingTo("10");
        assertThat(Amounts.wholeMoney(new BigDecimal("2.5"))).isEqualTo(new Money("INR", new BigDecimal("3.00")));
    }

    @Test
    void documentsShowAndTakeAmountsAsObjectsButStoreTheDecimal() throws Exception {
        RefundRequest refund = json.readValue("{\"amount\":{\"code\":\"INR\",\"value\":49.5}}", RefundRequest.class);
        assertThat(refund.amountValue()).isEqualByComparingTo("49.5");
        assertThat(refund.getAmountCurrency()).isEqualTo("INR");
        assertThat(json.writeValueAsString(refund)).contains("\"amount\":{\"code\":\"INR\",\"value\":49.50}").doesNotContain("amountValue");

        RefundRequest legacy = json.readValue("{\"amount\":20}", RefundRequest.class);
        assertThat(legacy.getAmount()).isEqualTo(new Money("INR", new BigDecimal("20.00")));

        FareConfig.VehicleRate rate = json.readValue("{\"base_fare\":30,\"perKmRate\":{\"code\":\"INR\",\"value\":12}}", FareConfig.VehicleRate.class);
        assertThat(rate.baseFareValue()).isEqualByComparingTo("30");
        // A per-unit rate is not an amount: an older client sending it as an object has its value taken, and it is shown as a number.
        assertThat(rate.getPerKmRate()).isEqualByComparingTo("12");
        assertThat(json.writeValueAsString(rate)).contains("\"minimumFare\":{\"code\":\"INR\",\"value\":0.00}")
                .contains("\"perKmRate\":12");

        FareConfig.VehicleRate plain = json.readValue("{\"perMinuteRate\":1.75,\"waiting_charge_per_min\":\"2\"}", FareConfig.VehicleRate.class);
        assertThat(plain.perMinuteRateValue()).isEqualByComparingTo("1.75");
        assertThat(plain.waitingChargePerMinValue()).isEqualByComparingTo("2");
    }
}
