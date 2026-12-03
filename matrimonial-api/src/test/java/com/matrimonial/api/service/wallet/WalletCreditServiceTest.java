package com.matrimonial.api.service.wallet;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.config.WalletProperties;
import com.matrimonial.api.exception.InsufficientCreditsException;
import com.matrimonial.api.exception.WalletRequestRejectedException;
import com.matrimonial.api.exception.WalletUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Spending, refunds and rewards against a mocked wallet client. */
@ExtendWith(MockitoExtension.class)
class WalletCreditServiceTest {

    @Mock
    private WalletClient walletClient;

    private WalletProperties properties;
    private WalletCreditService service;

    @BeforeEach
    void setUp() {
        properties = new WalletProperties();
        properties.getPrices().setContactReveal(new BigDecimal("15.00"));
        service = new WalletCreditService(walletClient, properties);
    }

    @Test
    void idempotencyKeyIsDeterministicPerUserActionAndTarget() {
        assertThat(WalletCreditService.idempotencyKey(CreditAction.CONTACT_REVEAL, "user-1", "profile-9"))
                .isEqualTo("MATRIMONY:CONTACT_REVEAL:user-1:profile-9");
    }

    @Test
    void spendChargesTheConfiguredPriceThenGrantsTheBenefit() {
        when(walletClient.consume("user-1", Money.of(new BigDecimal("15.00"), "INR"), "MATRIMONY_CONTACT_REVEAL", "profile-9", null,
                "MATRIMONY:CONTACT_REVEAL:user-1:profile-9")).thenReturn(new WalletJournal("j-1", "CONSUME", Money.of(new BigDecimal("15.00"), "INR"), false));

        String result = service.spend("user-1", CreditAction.CONTACT_REVEAL, "profile-9", "profile-9", () -> "granted");

        assertThat(result).isEqualTo("granted");
        verify(walletClient, never()).refund(anyString(), any(), anyString(), anyString());
    }

    @Test
    void insufficientWalletBalanceIsMatrimonysInsufficientCreditsAndGrantsNothing() {
        when(walletClient.consume(anyString(), any(), anyString(), anyString(), isNull(), anyString()))
                .thenThrow(new WalletRequestRejectedException(409, "INSUFFICIENT_BALANCE", "Not enough credits"));
        AtomicBoolean granted = new AtomicBoolean();

        assertThatThrownBy(() -> service.spend("user-1", CreditAction.EXTRA_INTEREST, "profile-2", "d",
                () -> granted.getAndSet(true)))
                .isInstanceOfSatisfying(InsufficientCreditsException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo("INSUFFICIENT_CREDITS");
                    assertThat(e.getHttpStatus().value()).isEqualTo(409);
                });
        assertThat(granted).isFalse();
    }

    @Test
    void otherWalletRefusalsAndOutagesPropagateAndGrantNothing() {
        when(walletClient.consume(anyString(), any(), anyString(), anyString(), isNull(), anyString()))
                .thenThrow(new WalletRequestRejectedException(409, "ACCOUNT_FROZEN", "frozen"))
                .thenThrow(new WalletUnavailableException("down", null));
        AtomicBoolean granted = new AtomicBoolean();

        assertThatThrownBy(() -> service.spend("user-1", CreditAction.PROFILE_BOOST, "p", "0", () -> granted.getAndSet(true)))
                .isInstanceOf(WalletRequestRejectedException.class);
        assertThatThrownBy(() -> service.spend("user-1", CreditAction.PROFILE_BOOST, "p", "0", () -> granted.getAndSet(true)))
                .isInstanceOf(WalletUnavailableException.class);
        assertThat(granted).isFalse();
    }

    @Test
    void aFailedBenefitAfterChargingIsRefundedAndTheFailureRethrown() {
        when(walletClient.consume(anyString(), any(), anyString(), anyString(), isNull(),
                eq("MATRIMONY:PROFILE_BOOST:user-1:0"))).thenReturn(new WalletJournal("j-1", "CONSUME", Money.of(new BigDecimal("10.00"), "INR"), false));
        IllegalStateException dbDown = new IllegalStateException("db down");

        assertThatThrownBy(() -> service.spend("user-1", CreditAction.PROFILE_BOOST, "profile-1", "0", () -> {
            throw dbDown;
        })).isSameAs(dbDown);

        verify(walletClient).refund("j-1", Money.of(new BigDecimal("10.00"), "INR"), WalletConstants.BENEFIT_FAILED_REFUND_REASON,
                "MATRIMONY:PROFILE_BOOST:user-1:0:REFUND");
    }

    @Test
    void aFailedRefundIsLoggedAndTheOriginalFailureStillRethrown() {
        when(walletClient.consume(anyString(), any(), anyString(), anyString(), isNull(), anyString()))
                .thenReturn(new WalletJournal("j-1", "CONSUME", Money.of(new BigDecimal("10.00"), "INR"), false));
        when(walletClient.refund(anyString(), any(), anyString(), anyString()))
                .thenThrow(new WalletUnavailableException("down", null));
        IllegalStateException dbDown = new IllegalStateException("db down");

        assertThatThrownBy(() -> service.spend("user-1", CreditAction.PROFILE_BOOST, "profile-1", "0", () -> {
            throw dbDown;
        })).isSameAs(dbDown);
    }

    @Test
    void customerReferralRewardIsAWalletGrantKeyedByTheReferral() {
        properties.setReferralRewardAmount(new BigDecimal("10.00"));

        service.grantReferralReward("user-9", "ref-1", 2);

        verify(walletClient).grant("user-9", Money.of(new BigDecimal("20.00"), "INR"), WalletConstants.REFERRAL_REWARD_REASON,
                "MATRIMONY_REFERRAL", "ref-1", "MATRIMONY:REFERRAL:ref-1");
    }

    @Test
    void agentCreatedCustomerIsLinkedWithItsOwnSource() {
        service.linkAgentCreatedCustomer("agent-1", "cust-1");

        verify(walletClient).linkAgent("cust-1", "agent-1", "AGENT_CREATED_CUSTOMER");
    }
}
