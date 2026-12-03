package com.matrimonial.api.util;

import com.matrimonial.api.config.MoneyProperties;
import org.springframework.stereotype.Component;

/**
 * The deployment currency for code that Jackson, not Spring, creates: {@link MoneyJsonDeserializer} reads a legacy bare number in
 * this currency. Set once at start-up from {@code matrimonial.currency}; {@link MoneyConstants#DEFAULT_CURRENCY} until then (and
 * in plain unit tests).
 */
@Component
public class MoneyDefaults {

    private static volatile String currency = MoneyConstants.DEFAULT_CURRENCY;

    public MoneyDefaults(MoneyProperties money) {
        use(money.getCurrency());
    }

    /** The deployment currency. */
    public static String currency() {
        return currency;
    }

    /** Sets the deployment currency (start-up, and tests that need another one). */
    static void use(String code) {
        currency = code == null || code.isBlank() ? MoneyConstants.DEFAULT_CURRENCY : code;
    }
}
