package com.matrimonial.api.service.payment;

import com.matrimonial.api.domain.CreditGrant;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.repository.CreditGrantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * Matrimony credit packs and counters are retired (Rider_WalletService is the only source of credits): purchase,
 * confirm, consume, balances and manual grants are gone (410 at the controllers, see CreditControllerTest), and a
 * refund of a historical pack purchase no longer writes credit_balances.
 */
@ExtendWith(MockitoExtension.class)
class CreditServiceTest {

    @Mock
    private CreditGrantRepository creditGrantRepository;

    private CreditService creditService;

    @BeforeEach
    void setUp() {
        creditService = new CreditService(creditGrantRepository);
    }

    @Test
    void revokingAHistoricalGrantTakesNothingBackAndSaysWhy() {
        when(creditGrantRepository.findByPaymentTransactionId("txn-1")).thenReturn(Optional.of(CreditGrant.builder()
                .profileId("profile-1").creditType(DomainEnums.CreditType.CONTACT_REVEAL).creditAmount(5)
                .paymentTransactionId("txn-1").build()));

        String outcome = creditService.revokeGrantForTransaction("txn-1");

        assertThat(outcome).contains("5 CONTACT_REVEAL").contains("RealBoom wallet").contains("nothing was taken back");
        verify(creditGrantRepository).findByPaymentTransactionId("txn-1");
        verifyNoMoreInteractions(creditGrantRepository);
    }

    @Test
    void revokingAPurchaseThatWasNeverFulfilledSaysSo() {
        when(creditGrantRepository.findByPaymentTransactionId("txn-2")).thenReturn(Optional.empty());

        assertThat(creditService.revokeGrantForTransaction("txn-2"))
                .isEqualTo("No credits had been granted for this payment, so nothing was taken back.");
    }
}
