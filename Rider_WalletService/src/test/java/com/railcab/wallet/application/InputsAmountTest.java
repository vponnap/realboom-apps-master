package com.railcab.wallet.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.wallet.domain.WalletDomainException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Amounts arrive as BigDecimal; the answers are the same as for the decimal strings they replace. */
class InputsAmountTest {

    @Test
    void positiveAmount() {
        assertThat(Inputs.positiveAmount(new BigDecimal("10.5")).value()).isEqualByComparingTo("10.50");
        assertThat(Inputs.positiveAmount(new BigDecimal("10.5")).toString()).isEqualTo("10.50");
        assertThatThrownBy(() -> Inputs.positiveAmount((BigDecimal) null)).isInstanceOf(WalletDomainException.class)
                .hasMessage("Amount is required");
        assertThatThrownBy(() -> Inputs.positiveAmount(BigDecimal.ZERO)).isInstanceOf(WalletDomainException.class)
                .hasMessage("Amount must be greater than zero");
        assertThatThrownBy(() -> Inputs.positiveAmount(new BigDecimal("1.001"))).isInstanceOf(WalletDomainException.class)
                .hasMessage("Amounts have at most 2 decimals");
    }

    @Test
    void namedAmountAllowsZeroButNotMissing() {
        assertThat(Inputs.amount(BigDecimal.ZERO, "platformFee").isZero()).isTrue();
        assertThatThrownBy(() -> Inputs.amount(null, "platformFee")).isInstanceOf(WalletDomainException.class)
                .hasMessage("platformFee is required");
    }

    @Test
    void optionalAmount() {
        assertThat(Inputs.optionalAmount(null)).isNull();
        assertThat(Inputs.optionalAmount(new BigDecimal("3")).toString()).isEqualTo("3.00");
    }
}
