package com.railcab.wallet.common.money;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

import java.io.IOException;
import java.math.BigDecimal;

/**
 * Jackson 2 twin of {@link MoneyAmountJsonDeserializer} (the outbox, the HTTP clients and the tests still use Jackson 2):
 * the object {@code {code, value}}, or a legacy bare number / decimal string read in the ledger currency.
 */
public class MoneyAmountJackson2Deserializer extends JsonDeserializer<MoneyAmount> {

    @Override
    public MoneyAmount deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        JsonToken token = p.currentToken();
        if (token == JsonToken.VALUE_NUMBER_INT || token == JsonToken.VALUE_NUMBER_FLOAT) {
            return new MoneyAmount(LedgerCurrency.code(), p.getDecimalValue());
        }
        if (token == JsonToken.VALUE_STRING) {
            String text = p.getText();
            return text == null || text.isBlank() ? null : new MoneyAmount(LedgerCurrency.code(), decimal(text, ctxt));
        }
        if (token != JsonToken.START_OBJECT) {
            return ctxt.reportInputMismatch(MoneyAmount.class, MoneyConstants.NOT_AN_AMOUNT);
        }
        String code = null;
        BigDecimal value = null;
        for (JsonToken t = p.nextToken(); t == JsonToken.FIELD_NAME; t = p.nextToken()) {
            String name = p.currentName();
            JsonToken v = p.nextToken();
            if (MoneyConstants.FIELD_CODE.equals(name)) {
                code = v == JsonToken.VALUE_NULL ? null : p.getText();
            } else if (MoneyConstants.FIELD_VALUE.equals(name)) {
                if (v == JsonToken.VALUE_NUMBER_INT || v == JsonToken.VALUE_NUMBER_FLOAT) {
                    value = p.getDecimalValue();
                } else if (v == JsonToken.VALUE_STRING) {
                    value = decimal(p.getText(), ctxt);
                } else if (v != JsonToken.VALUE_NULL) {
                    return ctxt.reportInputMismatch(MoneyAmount.class, MoneyConstants.NOT_AN_AMOUNT);
                }
            } else {
                p.skipChildren();
            }
        }
        return new MoneyAmount(code == null || code.isBlank() ? LedgerCurrency.code() : code.trim(), value);
    }

    private static BigDecimal decimal(String text, DeserializationContext ctxt) throws IOException {
        try {
            return new BigDecimal(text.trim());
        } catch (NumberFormatException e) {
            return ctxt.reportInputMismatch(MoneyAmount.class, MoneyConstants.NOT_AN_AMOUNT);
        }
    }
}
