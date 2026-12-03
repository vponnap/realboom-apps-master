package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.common.money.LedgerCurrency;
import com.railcab.wallet.common.money.MoneyAmount;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;

import java.math.BigDecimal;

/**
 * Reads an amount of a request. Amounts arrive as {@code {code, value}} (or, from callers not yet moved, a bare number or a
 * decimal string, already read in the ledger currency by the deserializer). Here they are checked and become the exact
 * {@link BigDecimal} the use cases take; every failure is a 400 VALIDATION_ERROR:
 * <ul>
 *   <li>the code must be an ISO 4217 currency, and the ledger's own currency (one deployment keeps one currency; the ledger
 *       never converts);</li>
 *   <li>the value must not be negative and must not have more decimals than the currency allows (it is never rounded).</li>
 * </ul>
 */
public final class WireAmount {

    private WireAmount() {
    }

    /** @return the amount's value, or null when no amount was sent */
    public static BigDecimal parse(MoneyAmount amount) {
        if (amount == null || amount.value() == null) {
            return null;
        }
        String code;
        try {
            code = MoneyAmount.normalise(amount.code());
        } catch (IllegalArgumentException e) {
            throw invalid(WebConstants.AMOUNT_UNKNOWN_CURRENCY);
        }
        if (!code.equals(LedgerCurrency.code())) {
            throw invalid(WebConstants.AMOUNT_OTHER_CURRENCY + LedgerCurrency.code());
        }
        BigDecimal value = amount.value();
        if (value.signum() < 0) {
            throw invalid(WebConstants.AMOUNT_NEGATIVE);
        }
        int decimals = MoneyAmount.decimals(code);
        if (value.stripTrailingZeros().scale() > decimals) {
            throw invalid(WebConstants.AMOUNT_TOO_MANY_DECIMALS_PREFIX + decimals + WebConstants.AMOUNT_TOO_MANY_DECIMALS_SUFFIX);
        }
        return value;
    }

    private static WalletDomainException invalid(String message) {
        return new WalletDomainException(WalletErrorCode.VALIDATION_ERROR, message);
    }
}
