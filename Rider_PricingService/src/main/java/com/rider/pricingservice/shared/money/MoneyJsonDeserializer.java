package com.rider.pricingservice.shared.money;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.rider.pricingservice.domain.DefaultCurrency;
import com.rider.pricingservice.domain.PricingConstants;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.Currency;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Reads a {@link Money}: the object {@code { "code": "INR", "value": 150.00 }} (the value may be a number or a numeric
 * string) and, during the rollout, the legacy shape (a bare number or numeric string), read in the service's configured
 * currency. A {@code null} amount, or an object whose value is null, reads as no amount. A code that is not ISO 4217, or a
 * value with more decimals than the currency allows, is refused (400 through the service's error handler).
 *
 * <p>Spring's Jackson builds this through the application context, so the configured {@link DefaultCurrency} is injected; an
 * {@code ObjectMapper} created outside Spring uses {@link PricingConstants#DEFAULT_CURRENCY}.
 */
public class MoneyJsonDeserializer extends StdDeserializer<Money> {

    private static final String CODE = "code";
    private static final String VALUE = "value";

    private final transient ObjectProvider<DefaultCurrency> defaultCurrency;

    /** Used by an {@code ObjectMapper} outside Spring: legacy amounts are read in the built-in default currency. */
    public MoneyJsonDeserializer() {
        this(null);
    }

    /** @param defaultCurrency the deployment's configured currency, used for legacy bare amounts */
    @Autowired
    public MoneyJsonDeserializer(ObjectProvider<DefaultCurrency> defaultCurrency) {
        super(Money.class);
        this.defaultCurrency = defaultCurrency;
    }

    @Override
    public Money deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        JsonNode node = parser.readValueAsTree();
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        String code;
        JsonNode valueNode;
        if (node.isObject()) {
            JsonNode codeNode = node.get(CODE);
            code = codeNode == null || codeNode.isNull() ? defaultCode() : codeNode.asText();
            valueNode = node.get(VALUE);
        } else {
            code = defaultCode();
            valueNode = node;
        }
        if (valueNode == null || valueNode.isNull()) {
            return null;
        }
        BigDecimal value = decimal(parser, valueNode);
        Currency currency;
        try {
            currency = Money.currency(code);
        } catch (IllegalArgumentException e) {
            throw InvalidFormatException.from(parser, e.getMessage(), code, Money.class);
        }
        if (!Money.fits(value, currency)) {
            throw InvalidFormatException.from(parser, "Amount " + value.toPlainString() + " has more decimal places than "
                    + currency.getCurrencyCode() + " allows", value, Money.class);
        }
        return Money.of(value, currency.getCurrencyCode());
    }

    @Override
    public Money getNullValue(DeserializationContext context) {
        return null;
    }

    private static BigDecimal decimal(JsonParser parser, JsonNode node) throws IOException {
        if (node.isNumber()) {
            return node.isFloatingPointNumber() ? new BigDecimal(node.asText()) : node.decimalValue();
        }
        if (node.isTextual()) {
            String text = node.asText().trim();
            try {
                return new BigDecimal(text);
            } catch (NumberFormatException e) {
                throw InvalidFormatException.from(parser, "Amount is not a number: " + text, text, Money.class);
            }
        }
        throw InvalidFormatException.from(parser, "Amount must be a number or {code, value}", node.toString(), Money.class);
    }

    private String defaultCode() {
        DefaultCurrency source = defaultCurrency == null ? null : defaultCurrency.getIfAvailable();
        String code = source == null ? null : source.currency();
        return code == null ? PricingConstants.DEFAULT_CURRENCY : code;
    }
}
