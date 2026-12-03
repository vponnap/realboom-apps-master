package com.matrimonial.api.util;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matrimonial.api.dto.CreateSubscriptionPlanRequest;
import com.matrimonial.api.dto.PreferenceRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Money stage 3: every amount on the wire is {code, value}; requests may still send the legacy bare number. */
class MoneyTest {

    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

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
        assertThatThrownBy(() -> Money.of(BigDecimal.ONE, "XYZ")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void writesTheObjectAndReadsBothShapes() throws Exception {
        assertThat(json.writeValueAsString(Money.of(new BigDecimal("499"), "INR"))).isEqualTo("{\"code\":\"INR\",\"value\":499.00}");
        assertThat(json.readValue("{\"code\":\"usd\",\"value\":\"12.5\"}", Money.class)).isEqualTo(new Money("USD", new BigDecimal("12.50")));
        assertThat(json.readValue("1200000", Money.class)).isEqualTo(new Money("INR", new BigDecimal("1200000.00")));
        assertThat(json.readValue("null", Money.class)).isNull();
        MoneyDefaults.use("AED");
        assertThat(json.readValue("\"10\"", Money.class)).isEqualTo(new Money("AED", new BigDecimal("10.00")));
    }

    @Test
    void anInvalidCodeOrTooManyDecimalsIsRejected() {
        assertThatThrownBy(() -> json.readValue("{\"code\":\"XYZ\",\"value\":1}", Money.class)).isInstanceOf(JsonMappingException.class);
        assertThatThrownBy(() -> json.readValue("{\"code\":\"INR\",\"value\":1.001}", Money.class)).isInstanceOf(JsonMappingException.class);
        assertThatThrownBy(() -> json.readValue("\"abc\"", Money.class)).isInstanceOf(JsonMappingException.class);
    }

    @Test
    void readingOtherServicesIsLenientAndBodyMapsAcceptBothShapes() throws Exception {
        var node = json.readTree("{\"a\":{\"code\":\"INR\",\"value\":10.555},\"b\":\"7\",\"c\":\"x\"}");
        assertThat(MoneyJson.read(node, "a", "INR")).isEqualTo(new Money("INR", new BigDecimal("10.56")));
        assertThat(MoneyJson.read(node, "b", "INR")).isEqualTo(new Money("INR", new BigDecimal("7.00")));
        assertThat(MoneyJson.read(node, "c", "INR")).isNull();
        assertThat(MoneyJson.fromBody(Map.of("code", "USD", "value", 5), "INR")).isEqualTo(new Money("USD", new BigDecimal("5.00")));
    }

    @Test
    void requestAmountsAreBoundedOnTheirValue() throws Exception {
        PreferenceRequest preference = json.readValue("{\"minAge\":21,\"maxAge\":30,\"minAnnualIncome\":{\"code\":\"INR\",\"value\":-1}}",
                PreferenceRequest.class);
        assertThat(validator.validate(preference)).anyMatch(v -> v.getPropertyPath().toString().equals("minAnnualIncome"));

        CreateSubscriptionPlanRequest plan = new CreateSubscriptionPlanRequest();
        plan.setPrice(Money.of(new BigDecimal("499"), "INR"));
        plan.setListPrice(Money.of(new BigDecimal("999"), "USD"));
        assertThat(validator.validate(plan)).anyMatch(v -> v.getMessage().contains("same currency"));
        plan.setListPrice(Money.of(new BigDecimal("0"), "INR"));
        assertThat(validator.validate(plan)).anyMatch(v -> v.getPropertyPath().toString().equals("listPrice"));
    }
}
