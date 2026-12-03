package com.rider.pricingservice.shared.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.rider.pricingservice.domain.DefaultCurrency;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/** Money on the wire is {code, value}; the legacy bare number or numeric string is still read, in the default currency. */
class MoneyJsonDeserializerTest {

    private final ObjectMapper mapper = new ObjectMapper();

    record Holder(Money amount) {
    }

    private Money read(String json) throws Exception {
        return mapper.readValue("{\"amount\":" + json + "}", Holder.class).amount();
    }

    @Test
    void readsTheObjectAndRoundsNothingAwayThatTheCurrencyAllows() throws Exception {
        assertThat(read("{\"code\":\"inr\",\"value\":150.5}")).isEqualTo(new Money("INR", new BigDecimal("150.50")));
        assertThat(read("{\"code\":\"JPY\",\"value\":\"1200\"}")).isEqualTo(new Money("JPY", new BigDecimal("1200")));
        assertThat(read("{\"code\":\"KWD\",\"value\":1.234}")).isEqualTo(new Money("KWD", new BigDecimal("1.234")));
    }

    @Test
    void readsTheLegacyNumberOrStringInTheDefaultCurrency() throws Exception {
        assertThat(read("150")).isEqualTo(new Money("INR", new BigDecimal("150.00")));
        assertThat(read("0.1")).isEqualTo(new Money("INR", new BigDecimal("0.10")));
        assertThat(read("\"99.90\"")).isEqualTo(new Money("INR", new BigDecimal("99.90")));
        assertThat(read("{\"value\":5}")).isEqualTo(new Money("INR", new BigDecimal("5.00")));
    }

    @Test
    void aMissingAmountIsNull() throws Exception {
        assertThat(read("null")).isNull();
        assertThat(read("{\"code\":\"INR\",\"value\":null}")).isNull();
        assertThat(mapper.readValue("{}", Holder.class).amount()).isNull();
    }

    @Test
    void refusesAnUnknownCodeTooManyDecimalsAndNonNumbers() {
        assertThatThrownBy(() -> read("{\"code\":\"XYZ1\",\"value\":1}")).isInstanceOf(InvalidFormatException.class)
                .hasMessageContaining("Unknown currency code");
        assertThatThrownBy(() -> read("{\"code\":\"INR\",\"value\":1.005}")).isInstanceOf(InvalidFormatException.class)
                .hasMessageContaining("more decimal places");
        assertThatThrownBy(() -> read("{\"code\":\"JPY\",\"value\":1.5}")).isInstanceOf(InvalidFormatException.class);
        assertThatThrownBy(() -> read("\"abc\"")).isInstanceOf(InvalidFormatException.class);
        assertThatThrownBy(() -> read("true")).isInstanceOf(InvalidFormatException.class);
    }

    @Test
    void writesTheObjectWithANumberValue() throws Exception {
        JsonNode json = mapper.readTree(mapper.writeValueAsString(new Holder(Money.of(new BigDecimal("150.5"), "inr"))));

        assertThat(json.get("amount").get("code").asText()).isEqualTo("INR");
        assertThat(json.get("amount").get("value").isNumber()).isTrue();
        assertThat(json.get("amount").get("value").decimalValue()).isEqualByComparingTo("150.50");
        assertThat(mapper.writeValueAsString(new Holder(null))).isEqualTo("{\"amount\":null}");
    }

    @Test
    @SuppressWarnings("unchecked")
    void theLegacyShapeIsReadInTheConfiguredCurrency() throws Exception {
        ObjectProvider<DefaultCurrency> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(() -> "AED");
        MoneyJsonDeserializer deserializer = new MoneyJsonDeserializer(provider);
        DeserializationContext context = mapper.getDeserializationContext();

        Money money = deserializer.deserialize(mapper.createParser("12.5"), context);

        assertThat(money).isEqualTo(new Money("AED", new BigDecimal("12.50")));
        assertThat(deserializer.getNullValue(context)).isNull();
    }

    @Test
    void helpersRoundAndHandleMissingAmounts() {
        assertThat(Money.of(new BigDecimal("10.005"), "INR").value()).isEqualByComparingTo("10.01");
        assertThat(Money.of(new BigDecimal("10.5"), "JPY").value()).isEqualByComparingTo("11");
        assertThat(Money.ofNullable(null, "INR")).isNull();
        assertThat(Money.valueOf(null)).isNull();
        assertThat(Money.codeOf(null)).isNull();
        assertThat(Money.codeOf(Money.of(BigDecimal.ONE, "usd"))).isEqualTo("USD");
        assertThatThrownBy(() -> Money.of(BigDecimal.ONE, " ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.of(BigDecimal.ONE, "NOPE")).isInstanceOf(IllegalArgumentException.class);
    }
}
