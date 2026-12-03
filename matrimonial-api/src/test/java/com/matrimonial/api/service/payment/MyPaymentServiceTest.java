package com.matrimonial.api.service.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.exception.PaymentTransactionAccessDeniedException;
import com.matrimonial.api.service.profile.ProfileService;

/** A member sees only their own receipts, newest first, with the gateway asked for the live status of one. */
class MyPaymentServiceTest {
    private ProfileService profiles;
    private PaymentTransactionService transactions;
    private MyPaymentService service;

    @BeforeEach
    void setUp() {
        profiles = mock(ProfileService.class);
        transactions = mock(PaymentTransactionService.class);
        service = new MyPaymentService(profiles, transactions, mock(SubscriptionPlanService.class), mock(CreditPackService.class));
        when(profiles.findOwnProfileOrThrow("u1")).thenReturn(Profile.builder().id("p1").build());
    }

    private PaymentTransaction transaction(String id, String profileId) {
        return PaymentTransaction.builder().id(id).profileId(profileId).type(DomainEnums.PaymentTransactionType.ONBOARDING_FEE)
                .referenceId("r").amount(BigDecimal.TEN).currency("INR").status(DomainEnums.PaymentStatus.SUCCEEDED)
                .gatewayType(DomainEnums.PaymentGatewayType.OFFLINE).createdAt(Instant.now()).updatedAt(Instant.now()).build();
    }

    @Test
    void theListIsPagedAndOnlyTheMembersOwn() {
        List<PaymentTransaction> all = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            all.add(transaction("t" + i, "p1"));
        }
        when(transactions.history("p1")).thenReturn(all);

        var page = service.list("u1", PageRequest.of(1, 2));

        assertThat(page.getTotalElements()).isEqualTo(5);
        assertThat(page.getContent()).extracting("id").containsExactly("t2", "t3");
        assertThat(page.getContent().get(0).getProductName()).isEqualTo("Onboarding fee");
    }

    @Test
    void aPageBeyondTheEndIsEmptyNotAnError() {
        when(transactions.history("p1")).thenReturn(List.of(transaction("t0", "p1")));

        assertThat(service.list("u1", PageRequest.of(3, 20)).getContent()).isEmpty();
    }

    @Test
    void onePaymentIsReCheckedAndReturned() {
        when(transactions.refreshStatus("t1")).thenReturn(transaction("t1", "p1"));

        assertThat(service.get("u1", "t1").getStatus()).isEqualTo(DomainEnums.PaymentStatus.SUCCEEDED);
    }

    @Test
    void anotherMembersPaymentIsRefused() {
        when(transactions.refreshStatus("t9")).thenReturn(transaction("t9", "someone-else"));

        assertThatThrownBy(() -> service.get("u1", "t9")).isInstanceOf(PaymentTransactionAccessDeniedException.class);
    }
}
