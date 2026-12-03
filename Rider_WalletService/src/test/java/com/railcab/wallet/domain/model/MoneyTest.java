package com.railcab.wallet.domain.model;

import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MoneyTest {

    @Test
    void alwaysCarriesScaleTwoAndPrintsThePlainWireForm() {
        assertThat(Money.of("10000").toString()).isEqualTo("10000.00");
        assertThat(Money.of("10000.5").toString()).isEqualTo("10000.50");
        assertThat(Money.of(new BigDecimal("1E+3")).toString()).isEqualTo("1000.00");
        assertThat(Money.of("0.10").value().scale()).isEqualTo(2);
        assertThat(Money.ZERO.toString()).isEqualTo("0.00");
    }

    @Test
    void refusesMoreThanTwoSignificantDecimalsInsteadOfRounding() {
        assertThatThrownBy(() -> Money.of("1.005"))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.VALIDATION_ERROR));
        // trailing zeros are not significant
        assertThat(Money.of("1.5000").toString()).isEqualTo("1.50");
    }

    @Test
    void refusesMissingAndNonNumericInput() {
        assertThatThrownBy(() -> Money.of((String) null)).isInstanceOf(WalletDomainException.class);
        assertThatThrownBy(() -> Money.of("  ")).isInstanceOf(WalletDomainException.class);
        assertThatThrownBy(() -> Money.of("ten")).isInstanceOf(WalletDomainException.class);
    }

    @Test
    void roundedUsesHalfEven() {
        assertThat(Money.rounded(new BigDecimal("2.345")).toString()).isEqualTo("2.34");
        assertThat(Money.rounded(new BigDecimal("2.355")).toString()).isEqualTo("2.36");
        assertThat(Money.rounded(new BigDecimal("2.3451")).toString()).isEqualTo("2.35");
        assertThat(Money.rounded(new BigDecimal("-2.345")).toString()).isEqualTo("-2.34");
    }

    @Test
    void positiveRejectsZeroAndNegatives() {
        assertThat(Money.positive("0.01").toString()).isEqualTo("0.01");
        assertThatThrownBy(() -> Money.positive("0")).isInstanceOf(WalletDomainException.class);
        assertThatThrownBy(() -> Money.positive("0.00")).isInstanceOf(WalletDomainException.class);
        assertThatThrownBy(() -> Money.positive("-5.00")).isInstanceOf(WalletDomainException.class);
    }

    @Test
    void arithmeticIsExactAndHandlesNegatives() {
        Money a = Money.of("0.10");
        Money b = Money.of("0.20");
        assertThat(a.plus(b)).isEqualTo(Money.of("0.30"));
        Money negative = a.minus(b);
        assertThat(negative.toString()).isEqualTo("-0.10");
        assertThat(negative.isNegative()).isTrue();
        assertThat(negative.negate()).isEqualTo(a);
        assertThat(Money.of("-5").isNegative()).isTrue();
        assertThat(Money.of("5").min(Money.of("3"))).isEqualTo(Money.of("3"));
        assertThat(Money.of("3").greaterThan(Money.of("2.99"))).isTrue();
        assertThat(Money.of("3").lessThan(Money.of("3.00"))).isFalse();
        assertThat(Money.of("0.00").isZero()).isTrue();
    }

    @Test
    void equalityIgnoresScale() {
        assertThat(Money.of("1")).isEqualTo(Money.of("1.00"));
        assertThat(Money.of("1").hashCode()).isEqualTo(Money.of("1.00").hashCode());
    }
}
