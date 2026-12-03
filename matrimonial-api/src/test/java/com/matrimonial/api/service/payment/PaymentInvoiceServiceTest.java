package com.matrimonial.api.service.payment;

import com.matrimonial.api.domain.CreditPack;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.SubscriptionPlan;
import com.matrimonial.api.dto.PaymentTransactionResponse;
import com.matrimonial.api.exception.PaymentTransactionAccessDeniedException;
import com.matrimonial.api.exception.SubscriptionPlanNotFoundException;
import com.matrimonial.api.service.profile.ProfileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentInvoiceServiceTest {

    @Mock
    private ProfileService profileService;

    @Mock
    private PaymentTransactionService paymentTransactionService;

    @Mock
    private SubscriptionPlanService subscriptionPlanService;

    @Mock
    private CreditPackService creditPackService;

    private PaymentInvoiceService paymentInvoiceService;

    private final Profile profile = Profile.builder().id("profile-1").build();

    @BeforeEach
    void setUp() {
        paymentInvoiceService = new PaymentInvoiceService(profileService, paymentTransactionService,
                subscriptionPlanService, creditPackService);
    }

    private PaymentTransaction transaction(String id, DomainEnums.PaymentTransactionType type, String referenceId, Instant createdAt) {
        return PaymentTransaction.builder()
                .id(id)
                .profileId("profile-1")
                .type(type)
                .referenceId(referenceId)
                .amount(new BigDecimal("499.00"))
                .currency("INR")
                .status(DomainEnums.PaymentStatus.SUCCEEDED)
                .gatewayType(DomainEnums.PaymentGatewayType.RAZORPAY)
                .gatewayReference("order_ABC123")
                .createdAt(createdAt)
                .updatedAt(createdAt)
                .build();
    }

    @Test
    void getMyPaymentsReturnsNewestFirstWithResolvedProductNames() {
        Instant now = Instant.now();
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(profile);
        when(paymentTransactionService.history("profile-1")).thenReturn(List.of(
                transaction("txn-old", DomainEnums.PaymentTransactionType.SUBSCRIPTION, "plan-1", now.minus(2, ChronoUnit.DAYS)),
                transaction("txn-new", DomainEnums.PaymentTransactionType.CREDIT_PACK, "pack-1", now)));
        when(subscriptionPlanService.findByIdOrThrow("plan-1"))
                .thenReturn(SubscriptionPlan.builder().id("plan-1").name("Premium Monthly").build());
        when(creditPackService.findByIdOrThrow("pack-1"))
                .thenReturn(CreditPack.builder().id("pack-1").name("100 Contact Reveals").build());

        Page<PaymentTransactionResponse> page = paymentInvoiceService.getMyPayments("user-1", PageRequest.of(0, 20));

        assertThat(page.getContent()).extracting(PaymentTransactionResponse::getId)
                .containsExactly("txn-new", "txn-old");
        assertThat(page.getContent()).extracting(PaymentTransactionResponse::getProductName)
                .containsExactly("100 Contact Reveals", "Premium Monthly");
    }

    /** Paging history must not fan out into one gateway call per row. */
    @Test
    void getMyPaymentsNeverRefreshesStatusFromTheGateway() {
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(profile);
        when(paymentTransactionService.history("profile-1")).thenReturn(List.of(
                transaction("txn-1", DomainEnums.PaymentTransactionType.CREDIT_PACK, "pack-1", Instant.now())));
        when(creditPackService.findByIdOrThrow("pack-1"))
                .thenReturn(CreditPack.builder().id("pack-1").name("100 Contact Reveals").build());

        paymentInvoiceService.getMyPayments("user-1", PageRequest.of(0, 20));

        verify(paymentTransactionService, never()).refreshStatus(org.mockito.ArgumentMatchers.anyString());
    }

    /** Opening one receipt is what settles an abandoned checkout - see PaymentInvoiceService. */
    @Test
    void getMyPaymentReturnsTheStatusRefreshedFromTheGateway() {
        Instant now = Instant.now();
        PaymentTransaction stored = transaction("txn-1", DomainEnums.PaymentTransactionType.CREDIT_PACK, "pack-1", now);
        stored.setStatus(DomainEnums.PaymentStatus.PENDING);
        PaymentTransaction refreshed = transaction("txn-1", DomainEnums.PaymentTransactionType.CREDIT_PACK, "pack-1", now);

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(profile);
        when(paymentTransactionService.findOrThrow("txn-1")).thenReturn(stored);
        when(paymentTransactionService.refreshStatus("txn-1")).thenReturn(refreshed);
        when(creditPackService.findByIdOrThrow("pack-1"))
                .thenReturn(CreditPack.builder().id("pack-1").name("100 Contact Reveals").build());

        PaymentTransactionResponse response = paymentInvoiceService.getMyPayment("user-1", "txn-1");

        assertThat(response.getStatus()).isEqualTo(DomainEnums.PaymentStatus.SUCCEEDED);
        assertThat(response.getGatewayReference()).isEqualTo("order_ABC123");
    }

    @Test
    void getMyPaymentRejectsSomeoneElsesTransaction() {
        PaymentTransaction someoneElses = transaction("txn-1", DomainEnums.PaymentTransactionType.CREDIT_PACK, "pack-1", Instant.now());
        someoneElses.setProfileId("profile-2");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(profile);
        when(paymentTransactionService.findOrThrow("txn-1")).thenReturn(someoneElses);

        assertThatThrownBy(() -> paymentInvoiceService.getMyPayment("user-1", "txn-1"))
                .isInstanceOf(PaymentTransactionAccessDeniedException.class);
        verify(paymentTransactionService, never()).refreshStatus("txn-1");
    }

    /** The charge happened; a since-deleted plan must not make the receipt unreadable. */
    @Test
    void aReceiptForADeletedProductStillRenders() {
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(profile);
        when(paymentTransactionService.history("profile-1")).thenReturn(List.of(
                transaction("txn-1", DomainEnums.PaymentTransactionType.SUBSCRIPTION, "plan-gone", Instant.now())));
        when(subscriptionPlanService.findByIdOrThrow("plan-gone")).thenThrow(new SubscriptionPlanNotFoundException());

        Page<PaymentTransactionResponse> page = paymentInvoiceService.getMyPayments("user-1", PageRequest.of(0, 20));

        assertThat(page.getContent()).singleElement()
                .satisfies(receipt -> {
                    assertThat(receipt.getProductName()).isNull();
                    assertThat(receipt.getAmount().value()).isEqualByComparingTo("499.00");
                });
    }
}
