package com.railcab.wallet.common.money;

import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

import java.math.BigDecimal;

/**
 * Reads a {@link MoneyAmount} with Jackson 3 (the web layer): the object {@code {code, value}} (value a number or a decimal
 * string), or the legacy forms still sent by older callers, a bare number or a decimal string, read in the ledger currency.
 * Numbers are read from their text, never through a double. Validation (known code, the ledger's currency, decimals, sign)
 * happens in the web adapter.
 */
public class MoneyAmountJsonDeserializer extends ValueDeserializer<MoneyAmount> {

    @Override
    public MoneyAmount deserialize(JsonParser p, DeserializationContext ctxt) throws JacksonException {
        JsonToken token = p.currentToken();
        if (token == JsonToken.VALUE_NUMBER_INT || token == JsonToken.VALUE_NUMBER_FLOAT) {
            return new MoneyAmount(LedgerCurrency.code(), p.getDecimalValue());
        }
        if (token == JsonToken.VALUE_STRING) {
            String text = p.getString();
            return text == null || text.isBlank() ? null : new MoneyAmount(LedgerCurrency.code(), decimal(text, ctxt));
        }
        if (token != JsonToken.START_OBJECT) {
            return ctxt.reportInputMismatch(MoneyAmount.class, MoneyConstants.NOT_AN_AMOUNT);
        }
        String code = null;
        BigDecimal value = null;
        for (JsonToken t = p.nextToken(); t == JsonToken.PROPERTY_NAME; t = p.nextToken()) {
            String name = p.currentName();
            JsonToken v = p.nextToken();
            if (MoneyConstants.FIELD_CODE.equals(name)) {
                code = v == JsonToken.VALUE_NULL ? null : p.getString();
            } else if (MoneyConstants.FIELD_VALUE.equals(name)) {
                if (v == JsonToken.VALUE_NUMBER_INT || v == JsonToken.VALUE_NUMBER_FLOAT) {
                    value = p.getDecimalValue();
                } else if (v == JsonToken.VALUE_STRING) {
                    value = decimal(p.getString(), ctxt);
                } else if (v != JsonToken.VALUE_NULL) {
                    return ctxt.reportInputMismatch(MoneyAmount.class, MoneyConstants.NOT_AN_AMOUNT);
                }
            } else {
                p.skipChildren();
            }
        }
        return new MoneyAmount(code == null || code.isBlank() ? LedgerCurrency.code() : code.trim(), value);
    }

    private static BigDecimal decimal(String text, DeserializationContext ctxt) {
        try {
            return new BigDecimal(text.trim());
        } catch (NumberFormatException e) {
            return ctxt.reportInputMismatch(MoneyAmount.class, MoneyConstants.NOT_AN_AMOUNT);
        }
    }
}
