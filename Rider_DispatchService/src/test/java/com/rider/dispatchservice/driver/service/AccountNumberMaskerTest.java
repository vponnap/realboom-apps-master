package com.rider.dispatchservice.driver.service;

import com.rider.dispatchservice.driver.dto.PayoutAccountResponse;
import com.rider.dispatchservice.driver.model.DriverPayoutAccountEntity;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class AccountNumberMaskerTest {

    @Test
    void masksAllButTheLastFourDigits() {
        assertThat(AccountNumberMasker.mask("1234567890")).isEqualTo("XXXXXX7890");
        assertThat(AccountNumberMasker.mask("123456789012345678")).isEqualTo("XXXXXXXXXXXXXX5678");
        assertThat(AccountNumberMasker.last4("1234567890")).isEqualTo("7890");
    }

    @Test
    void shortOrMissingValuesRevealNothing() {
        assertThat(AccountNumberMasker.mask("1234")).isEqualTo("XXXX");
        assertThat(AccountNumberMasker.last4("1234")).isNull();
        assertThat(AccountNumberMasker.mask(null)).isNull();
        assertThat(AccountNumberMasker.mask("")).isEmpty();
        assertThat(AccountNumberMasker.last4(null)).isNull();
    }

    @Test
    void responseNeverCarriesTheFullNumber() {
        DriverPayoutAccountEntity account = new DriverPayoutAccountEntity();
        account.setAccountHolderName("Ravi Kumar");
        account.setAccountNumber("123456781234");
        account.setIfscCode("HDFC0001234");
        account.setBankName("HDFC Bank");
        LocalDateTime updated = LocalDateTime.of(2026, 11, 8, 10, 0);
        account.setUpdatedAt(updated);

        PayoutAccountResponse response = AccountNumberMasker.toResponse(account);

        assertThat(response.getAccountHolderName()).isEqualTo("Ravi Kumar");
        assertThat(response.getAccountNumberMasked()).isEqualTo("XXXXXXXX1234");
        assertThat(response.getAccountNumberLast4()).isEqualTo("1234");
        assertThat(response.getIfscCode()).isEqualTo("HDFC0001234");
        assertThat(response.getBankName()).isEqualTo("HDFC Bank");
        assertThat(response.getUpdatedAt()).isEqualTo(updated);
        assertThat(response.toString()).doesNotContain("123456781234");
    }
}
