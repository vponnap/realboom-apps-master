package com.rider.admin.shared.money;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;

/**
 * Reads a {@link Money} from either shape: the object {@code {"code": "INR", "value": 150.00}} (the value may be a number or
 * numeric text; a missing code means the deployment currency), or the legacy bare number / numeric text, read in the deployment
 * currency ({@link MoneyDefaults#currency()}). A JSON null is a missing amount. An unknown currency code, a non-numeric value or
 * a value with more decimals than the currency allows fails the request (400 through the usual unreadable-body handling).
 */
public class MoneyJsonDeserializer extends JsonDeserializer<Money> {

    @Override
    public Money deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        JsonNode node = parser.readValueAsTree();
        try {
            return MoneyJson.read(node, MoneyDefaults.currency(), true);
        } catch (IllegalArgumentException invalid) {
            return (Money) context.handleWeirdStringValue(Money.class, String.valueOf(node), invalid.getMessage());
        }
    }

    @Override
    public Money getNullValue(DeserializationContext context) {
        return null;
    }
}
