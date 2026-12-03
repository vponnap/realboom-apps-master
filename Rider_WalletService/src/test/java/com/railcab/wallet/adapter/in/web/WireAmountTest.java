package com.railcab.wallet.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.wallet.common.money.LedgerCurrency;
import com.railcab.wallet.common.money.MoneyAmount;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import java.math.BigDecimal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A request amount ({code, value}) is checked at the web edge and becomes the exact value the use cases take. */
class WireAmountTest {

    private String before;

    /** The ledger currency is JVM-wide (Spring tests set XTS): pin INR here and give the previous value back. */
    @BeforeEach
    void pinLedgerCurrency() {
        before = LedgerCurrency.code();
        LedgerCurrency.configure("INR");
    }

    @AfterEach
    void restoreLedgerCurrency() {
        LedgerCurrency.configure(before);
    }

    private static void assertInvalid(MoneyAmount amount, String message) {
        assertThatThrownBy(() -> WireAmount.parse(amount))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.VALIDATION_ERROR))
                .hasMessageContaining(message);
    }

    @Test
    void anAmountInTheLedgerCurrencyIsReadExactly() {
        assertThat(WireAmount.parse(new MoneyAmount("INR", new BigDecimal("100.10")))).isEqualByComparingTo("100.10");
        assertThat(WireAmount.parse(new MoneyAmount("inr", new BigDecimal("7")))).isEqualByComparingTo("7.00");
        // never rounded: the scale the caller sent is kept
        assertThat(WireAmount.parse(new MoneyAmount("INR", new BigDecimal("2.5"))).scale()).isEqualTo(1);
    }

    @Test
    void noAmountIsNull() {
        assertThat(WireAmount.parse(null)).isNull();
        assertThat(WireAmount.parse(new MoneyAmount("INR", null))).isNull();
    }

    @Test
    void anUnknownOrForeignCurrencyIsRefused() {
        assertInvalid(new MoneyAmount("XYZ1", BigDecimal.TEN), "ISO 4217");
        assertInvalid(new MoneyAmount("", BigDecimal.TEN), "ISO 4217");
        // the ledger never converts: only its own currency is accepted
        assertInvalid(new MoneyAmount("USD", BigDecimal.TEN), "Amounts must be in INR");
    }

    @Test
    void negativeOrTooPreciseValuesAreRefused() {
        assertInvalid(new MoneyAmount("INR", new BigDecimal("-1")), "negative");
        assertInvalid(new MoneyAmount("INR", new BigDecimal("1.001")), "at most 2 decimals");
        // trailing zeros are not extra decimals
        assertThat(WireAmount.parse(new MoneyAmount("INR", new BigDecimal("1.5000")))).isEqualByComparingTo("1.50");
    }
}
