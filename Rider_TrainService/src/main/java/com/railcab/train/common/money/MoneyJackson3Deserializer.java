package com.railcab.train.common.money;

import java.math.BigDecimal;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.deser.std.StdDeserializer;

/**
 * Jackson 3 twin of {@link MoneyJsonDeserializer} (Spring MVC in this Boot 4 service reads request bodies with Jackson
 * 3): the object {@code {"code": "INR", "value": 150.00}} (value a number or numeric string) or the legacy bare number or
 * numeric string in the deployment's currency. An invalid code, a non-number or too many decimals is refused (400).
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
