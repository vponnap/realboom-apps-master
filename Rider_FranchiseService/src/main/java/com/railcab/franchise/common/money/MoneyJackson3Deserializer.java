package com.railcab.franchise.common.money;

import java.math.BigDecimal;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.deser.std.StdDeserializer;

/**
 * The Jackson 3 twin of {@link MoneyJsonDeserializer}: Boot 4 reads request bodies (Spring MVC) and WebClient answers with Jackson
 * 3, which does not see Jackson 2's {@code @JsonDeserialize}. Same rules: the object {@code {"code": "INR", "value": 150.00}} (the
 * value a number or numeric string, a missing code the deployment currency), or the legacy bare number or numeric string in the
 * deployment currency ({@link MoneyDefaults#currency()}). JSON null and {@code value: null} read as null. An invalid code, a
 * non-numeric value or more decimals than the currency allows is refused, which the web layer answers with 400.
 */
public class MoneyJackson3Deserializer extends StdDeserializer<Money> {

    private static final String CODE = "code";
    private static final String VALUE = "value";

    /** Creates the deserializer (Jackson instantiates it through {@code @JsonDeserialize}). */
    public MoneyJackson3Deserializer() {
        super(Money.class);
    }

    @Override
    public Money deserialize(JsonParser p, DeserializationContext ctxt) {
        JsonToken token = p.currentToken();
        if (token == JsonToken.VALUE_NUMBER_INT || token == JsonToken.VALUE_NUMBER_FLOAT) {
            return read(ctxt, MoneyDefaults.currency(), p.getDecimalValue());
        }
        if (token == JsonToken.VALUE_STRING) {
            String text = p.getString();
            return text == null || text.isBlank() ? null : read(ctxt, MoneyDefaults.currency(), number(ctxt, text));
        }
        if (token == JsonToken.START_OBJECT) {
            JsonNode node = ctxt.readTree(p);
            JsonNode value = node.get(VALUE);
            if (value == null || value.isNull()) {
                return null;
            }
            BigDecimal amount = value.isNumber() ? value.decimalValue() : number(ctxt, value.asString());
            JsonNode code = node.get(CODE);
            return read(ctxt, code == null || code.isNull() ? MoneyDefaults.currency() : code.asString(), amount);
        }
        return (Money) ctxt.handleUnexpectedToken(Money.class, p);
    }

    @Override
    public Money getNullValue(DeserializationContext ctxt) {
        return null;
    }

    private static Money read(DeserializationContext ctxt, String code, BigDecimal value) {
        try {
            return Money.parse(code, value);
        } catch (IllegalArgumentException e) {
            throw ctxt.weirdStringException(code + " " + value, Money.class, e.getMessage());
        }
    }

    private static BigDecimal number(DeserializationContext ctxt, String text) {
        try {
            return new BigDecimal(text.trim());
        } catch (NumberFormatException e) {
            throw ctxt.weirdStringException(text, Money.class, "not a number");
        }
    }
}
