package com.matrimonial.api.service.payment;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.exception.PaymentTransactionNotFoundException;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import com.matrimonial.api.service.payment.gateway.PaymentCustomerInfo;
import com.matrimonial.api.service.payment.gateway.PaymentGatewayClient;
import com.matrimonial.api.service.payment.gateway.PaymentGatewayClientResolver;
import com.matrimonial.api.service.payment.gateway.PaymentSessionResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentTransactionServiceTest {

    @Mock
    private PaymentTransactionRepository paymentTransactionRepository;

    @Mock
    private PaymentGatewayClientResolver paymentGatewayClientResolver;

    @Mock
    private PaymentGatewayClient paymentGatewayClient;

    private PaymentTransactionService paymentTransactionService;

    private final PaymentCustomerInfo customer = new PaymentCustomerInfo("user-1", "Alice", "alice@test.local", null);

    @BeforeEach
    void setUp() {
        paymentTransactionService = new PaymentTransactionService(paymentTransactionRepository, paymentGatewayClientResolver, true);
    }

    @Test
    void initiateIsRefusedWhenOnlinePaymentsAreDisabled() {
        PaymentTransactionService disabled = new PaymentTransactionService(paymentTransactionRepository, paymentGatewayClientResolver, false);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> disabled.initiate("profile-1",
                        DomainEnums.PaymentTransactionType.CREDIT_PACK, "pack-1", java.math.BigDecimal.TEN, "INR", "Pack", customer))
                .isInstanceOf(com.matrimonial.api.exception.OnlinePaymentsDisabledException.class);

        org.mockito.Mockito.verifyNoInteractions(paymentTransactionRepository, paymentGatewayClientResolver);
    }

    /**
     * The dev gateway and a client-SDK gateway both come back without a redirect url, so
     * the completion mode is what keeps them apart - getting this wrong once meant
     * auto-confirming Razorpay checkouts nobody had paid for.
     */
    /** An abandoned checkout must not sit as PENDING in the customer's history forever. */
    @Test
    void refreshStatusExpiresACheckoutTheCustomerWalkedAwayFrom() {
        PaymentTransaction abandoned = pendingTransactionCreatedAt(Instant.now().minus(31, java.time.temporal.ChronoUnit.MINUTES));
        when(paymentTransactionRepository.findById("txn-1")).thenReturn(Optional.of(abandoned));
        when(paymentGatewayClientResolver.resolve(DomainEnums.PaymentGatewayType.RAZORPAY)).thenReturn(paymentGatewayClient);
        when(paymentGatewayClient.fetchPaymentStatus(any())).thenReturn(DomainEnums.PaymentStatus.PENDING);
        when(paymentTransactionRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentTransaction result = paymentTransactionService.refreshStatus("txn-1");

        assertThat(result.getStatus()).isEqualTo(DomainEnums.PaymentStatus.EXPIRED);
    }

    /** Expiring a payment the customer is still making would be far worse than showing PENDING. */
    @Test
    void refreshStatusLeavesACheckoutInsideTheWindowPending() {
        PaymentTransaction inFlight = pendingTransactionCreatedAt(Instant.now().minus(5, java.time.temporal.ChronoUnit.MINUTES));
        when(paymentTransactionRepository.findById("txn-1")).thenReturn(Optional.of(inFlight));
        when(paymentGatewayClientResolver.resolve(DomainEnums.PaymentGatewayType.RAZORPAY)).thenReturn(paymentGatewayClient);
        when(paymentGatewayClient.fetchPaymentStatus(any())).thenReturn(DomainEnums.PaymentStatus.PENDING);

        PaymentTransaction result = paymentTransactionService.refreshStatus("txn-1");

        assertThat(result.getStatus()).isEqualTo(DomainEnums.PaymentStatus.PENDING);
        verify(paymentTransactionRepository, never()).save(any(PaymentTransaction.class));
    }

    /** A payment that lands late still wins over the expiry window. */
    @Test
    void refreshStatusPrefersALateGatewaySuccessOverExpiry() {
        PaymentTransaction lateButPaid = pendingTransactionCreatedAt(Instant.now().minus(2, java.time.temporal.ChronoUnit.HOURS));
        when(paymentTransactionRepository.findById("txn-1")).thenReturn(Optional.of(lateButPaid));
        when(paymentGatewayClientResolver.resolve(DomainEnums.PaymentGatewayType.RAZORPAY)).thenReturn(paymentGatewayClient);
        when(paymentGatewayClient.fetchPaymentStatus(any())).thenReturn(DomainEnums.PaymentStatus.SUCCEEDED);
        when(paymentTransactionRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentTransaction result = paymentTransactionService.refreshStatus("txn-1");

        assertThat(result.getStatus()).isEqualTo(DomainEnums.PaymentStatus.SUCCEEDED);
    }

    private PaymentTransaction pendingTransactionCreatedAt(Instant createdAt) {
        return PaymentTransaction.builder()
                .id("txn-1")
                .profileId("profile-1")
                .type(DomainEnums.PaymentTransactionType.CREDIT_PACK)
                .referenceId("pack-1")
                .amount(BigDecimal.TEN)
                .currency("INR")
                .status(DomainEnums.PaymentStatus.PENDING)
                .gatewayType(DomainEnums.PaymentGatewayType.RAZORPAY)
                .gatewayReference("order_ABC123")
                .createdAt(createdAt)
                .updatedAt(createdAt)
                .build();
    }

    @Test
    void initiateReportsClientSdkAndPassesTheWidgetParametersThrough() {
        when(paymentGatewayClientResolver.resolveActive()).thenReturn(paymentGatewayClient);
        when(paymentGatewayClient.getGatewayType()).thenReturn(DomainEnums.PaymentGatewayType.RAZORPAY);
        when(paymentGatewayClient.createPaymentSession(any(), any(), any(), any(), any()))
                .thenReturn(new PaymentSessionResult("order_ABC123", null, null,
                        java.util.Map.of("keyId", "rzp_test_key", "orderId", "order_ABC123")));
        when(paymentTransactionRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentInitiationResult result = paymentTransactionService.initiate("profile-1", DomainEnums.PaymentTransactionType.CREDIT_PACK,
                "pack-1", BigDecimal.TEN, "INR", "Contact Reveal x10", customer);

        assertThat(result.completionMode()).isEqualTo(DomainEnums.CheckoutCompletionMode.CLIENT_SDK);
        assertThat(result.clientParams()).containsEntry("orderId", "order_ABC123");
        assertThat(result.redirectUrl()).isNull();
        assertThat(result.transaction().getGatewayReference()).isEqualTo("order_ABC123");
    }

    /** No payment step at all - the only case a client may confirm without a gateway leg. */
    @Test
    void initiateReportsAutoConfirmForTheDevGateway() {
        when(paymentGatewayClientResolver.resolveActive()).thenReturn(paymentGatewayClient);
        when(paymentGatewayClient.getGatewayType()).thenReturn(DomainEnums.PaymentGatewayType.DEV_LOGGING);
        when(paymentGatewayClient.createPaymentSession(any(), any(), any(), any(), any()))
                .thenReturn(PaymentSessionResult.redirect("dev-ref-1", null));
        when(paymentTransactionRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentInitiationResult result = paymentTransactionService.initiate("profile-1", DomainEnums.PaymentTransactionType.SUBSCRIPTION,
                "plan-1", BigDecimal.TEN, "INR", "Premium Monthly", customer);

        assertThat(result.completionMode()).isEqualTo(DomainEnums.CheckoutCompletionMode.AUTO_CONFIRM);
        assertThat(result.clientParams()).isNull();
    }

    @Test
    void initiateCreatesAPendingTransactionWithTheGatewaySessionReference() {
        when(paymentGatewayClientResolver.resolveActive()).thenReturn(paymentGatewayClient);
        when(paymentGatewayClient.getGatewayType()).thenReturn(DomainEnums.PaymentGatewayType.DEV_LOGGING);
        when(paymentGatewayClient.createPaymentSession(any(), any(), any(), any(), any()))
                .thenReturn(PaymentSessionResult.redirect("dev-ref-1", null));
        when(paymentTransactionRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentInitiationResult result = paymentTransactionService.initiate("profile-1", DomainEnums.PaymentTransactionType.SUBSCRIPTION,
                "plan-1", BigDecimal.TEN, "INR", "Premium Monthly", customer);

        assertThat(result.transaction().getStatus()).isEqualTo(DomainEnums.PaymentStatus.PENDING);
        assertThat(result.transaction().getGatewayReference()).isEqualTo("dev-ref-1");
        assertThat(result.transaction().getGatewayType()).isEqualTo(DomainEnums.PaymentGatewayType.DEV_LOGGING);
        verify(paymentTransactionRepository, org.mockito.Mockito.times(2)).save(any(PaymentTransaction.class));
    }

    @Test
    void refreshStatusUpdatesAPendingTransactionWhenTheGatewayReportsANewStatus() {
        PaymentTransaction pending = pendingTransaction();
        when(paymentTransactionRepository.findById("txn-1")).thenReturn(Optional.of(pending));
        when(paymentGatewayClientResolver.resolve(DomainEnums.PaymentGatewayType.DEV_LOGGING)).thenReturn(paymentGatewayClient);
        when(paymentGatewayClient.fetchPaymentStatus("dev-ref-1")).thenReturn(DomainEnums.PaymentStatus.SUCCEEDED);
        when(paymentTransactionRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentTransaction result = paymentTransactionService.refreshStatus("txn-1");

        assertThat(result.getStatus()).isEqualTo(DomainEnums.PaymentStatus.SUCCEEDED);
    }

    @Test
    void refreshStatusIsANoOpOnceTheTransactionIsAlreadyTerminal() {
        PaymentTransaction succeeded = pendingTransaction();
        succeeded.setStatus(DomainEnums.PaymentStatus.SUCCEEDED);
        when(paymentTransactionRepository.findById("txn-1")).thenReturn(Optional.of(succeeded));

        PaymentTransaction result = paymentTransactionService.refreshStatus("txn-1");

        assertThat(result.getStatus()).isEqualTo(DomainEnums.PaymentStatus.SUCCEEDED);
        verify(paymentGatewayClientResolver, never()).resolve(any());
        verify(paymentTransactionRepository, never()).save(any());
    }

    @Test
    void refreshStatusThrowsWhenTransactionMissing() {
        when(paymentTransactionRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentTransactionService.refreshStatus("missing"))
                .isInstanceOf(PaymentTransactionNotFoundException.class);
    }

    @Test
    void historyReturnsAllTransactionsForAProfile() {
        when(paymentTransactionRepository.findByProfileIdOrderByCreatedAtDesc("profile-1")).thenReturn(List.of(pendingTransaction()));

        List<PaymentTransaction> history = paymentTransactionService.history("profile-1");

        assertThat(history).hasSize(1);
    }

    private PaymentTransaction pendingTransaction() {
        Instant now = Instant.now();
        return PaymentTransaction.builder()
                .id("txn-1")
                .profileId("profile-1")
                .type(DomainEnums.PaymentTransactionType.SUBSCRIPTION)
                .referenceId("plan-1")
                .amount(BigDecimal.TEN)
                .currency("INR")
                .status(DomainEnums.PaymentStatus.PENDING)
                .gatewayType(DomainEnums.PaymentGatewayType.DEV_LOGGING)
                .gatewayReference("dev-ref-1")
                .createdAt(now)
                .updatedAt(now)
                .build();
    }
}
