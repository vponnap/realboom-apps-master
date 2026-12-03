package com.matrimonial.api.service.payment;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Refund;
import com.matrimonial.api.dto.PaymentRefundRequest;
import com.matrimonial.api.dto.PaymentStatusOverrideRequest;
import com.matrimonial.api.dto.RefundResponse;
import com.matrimonial.api.exception.InvalidPaymentStatusOverrideException;
import com.matrimonial.api.exception.InvalidRefundException;
import com.matrimonial.api.exception.RefundAlreadyIssuedException;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.RefundRepository;
import com.matrimonial.api.service.ops.AuditLogService;
import com.matrimonial.api.service.payment.gateway.PaymentGatewayClient;
import com.matrimonial.api.service.payment.gateway.PaymentGatewayClientResolver;
import com.matrimonial.api.service.payment.gateway.RefundResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OpsPaymentServiceTest {

    @Mock private PaymentTransactionRepository paymentTransactionRepository;
    @Mock private PaymentTransactionService paymentTransactionService;
    @Mock private RefundRepository refundRepository;
    @Mock private PaymentGatewayClientResolver paymentGatewayClientResolver;
    @Mock private SubscriptionPlanService subscriptionPlanService;
    @Mock private CreditPackService creditPackService;
    @Mock private SubscriptionService subscriptionService;
    @Mock private CreditService creditService;
    @Mock private ProfileRepository profileRepository;
    @Mock private AuditLogService auditLogService;
    @Mock private PaymentGatewayClient paymentGatewayClient;
    @Mock private com.matrimonial.api.service.sales.MatrimonySaleReversalService saleReversals;

    private OpsPaymentService opsPaymentService;

    @BeforeEach
    void setUp() {
        opsPaymentService = new OpsPaymentService(paymentTransactionRepository, paymentTransactionService,
                refundRepository, paymentGatewayClientResolver, subscriptionPlanService, creditPackService,
                subscriptionService, creditService, profileRepository, auditLogService, saleReversals);
        when(paymentTransactionRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refundRepository.save(any(Refund.class))).thenAnswer(inv -> {
            Refund refund = inv.getArgument(0);
            refund.setId("refund-1");
            return refund;
        });
        when(refundRepository.findByPaymentTransactionId(anyString())).thenReturn(Optional.empty());
    }

    private PaymentTransaction transaction(DomainEnums.PaymentStatus status,
                                            DomainEnums.PaymentTransactionType type) {
        return PaymentTransaction.builder()
                .id("txn-1")
                .profileId("profile-1")
                .type(type)
                .referenceId("pack-1")
                .amount(new BigDecimal("499.00"))
                .currency("INR")
                .status(status)
                .gatewayType(DomainEnums.PaymentGatewayType.RAZORPAY)
                .gatewayReference("order_ABC123")
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
    }

    private PaymentRefundRequest refundRequest(DomainEnums.RefundMode mode) {
        PaymentRefundRequest request = new PaymentRefundRequest();
        request.setMode(mode);
        request.setReason("Customer charged twice");
        return request;
    }

    // ── manual status override ────────────────────────────────────────────

    /** An override into a non-final status would just be undone by the next gateway check. */
    @Test
    void overrideRejectsANonTerminalStatus() {
        when(paymentTransactionService.findOrThrow("txn-1"))
                .thenReturn(transaction(DomainEnums.PaymentStatus.PENDING, DomainEnums.PaymentTransactionType.CREDIT_PACK));
        PaymentStatusOverrideRequest request = new PaymentStatusOverrideRequest();
        request.setStatus(DomainEnums.PaymentStatus.PENDING);
        request.setReason("because");

        assertThatThrownBy(() -> opsPaymentService.overrideStatus("ops-1", "txn-1", request))
                .isInstanceOf(InvalidPaymentStatusOverrideException.class);
        verify(paymentTransactionRepository, never()).save(any());
    }

    @Test
    void overrideRejectsSettingTheStatusItAlreadyHas() {
        when(paymentTransactionService.findOrThrow("txn-1"))
                .thenReturn(transaction(DomainEnums.PaymentStatus.SUCCEEDED, DomainEnums.PaymentTransactionType.CREDIT_PACK));
        PaymentStatusOverrideRequest request = new PaymentStatusOverrideRequest();
        request.setStatus(DomainEnums.PaymentStatus.SUCCEEDED);
        request.setReason("because");

        assertThatThrownBy(() -> opsPaymentService.overrideStatus("ops-1", "txn-1", request))
                .isInstanceOf(InvalidPaymentStatusOverrideException.class);
    }

    /** A human moving money-backed state must always leave a trace. */
    @Test
    void overrideRecordsAnAuditEntry() {
        when(paymentTransactionService.findOrThrow("txn-1"))
                .thenReturn(transaction(DomainEnums.PaymentStatus.PENDING, DomainEnums.PaymentTransactionType.CREDIT_PACK));
        PaymentStatusOverrideRequest request = new PaymentStatusOverrideRequest();
        request.setStatus(DomainEnums.PaymentStatus.SUCCEEDED);
        request.setReason("Gateway webhook never arrived");

        opsPaymentService.overrideStatus("ops-1", "txn-1", request);

        verify(auditLogService).record(eq("ops-1"), eq(DomainEnums.AuditAction.PAYMENT_STATUS_OVERRIDDEN),
                eq(DomainEnums.AuditEntityType.PAYMENT_TRANSACTION), eq("txn-1"),
                org.mockito.ArgumentMatchers.contains("Gateway webhook never arrived"));
    }

    /** Overriding must not itself hand out entitlements - confirm remains the only grant path. */
    @Test
    void overrideToSucceededDoesNotGrantEntitlements() {
        when(paymentTransactionService.findOrThrow("txn-1"))
                .thenReturn(transaction(DomainEnums.PaymentStatus.PENDING, DomainEnums.PaymentTransactionType.SUBSCRIPTION));
        PaymentStatusOverrideRequest request = new PaymentStatusOverrideRequest();
        request.setStatus(DomainEnums.PaymentStatus.SUCCEEDED);
        request.setReason("Reconciled against the bank statement");

        opsPaymentService.overrideStatus("ops-1", "txn-1", request);

        verify(subscriptionService, never()).revokeForTransaction(anyString(), anyString());
        verify(creditService, never()).revokeGrantForTransaction(anyString());
    }

    // ── refunds ───────────────────────────────────────────────────────────

    @Test
    void refundSendsMoneyBackThroughTheGatewayAndReversesCredits() {
        when(paymentTransactionService.findOrThrow("txn-1"))
                .thenReturn(transaction(DomainEnums.PaymentStatus.SUCCEEDED, DomainEnums.PaymentTransactionType.CREDIT_PACK));
        when(paymentGatewayClientResolver.resolve(DomainEnums.PaymentGatewayType.RAZORPAY)).thenReturn(paymentGatewayClient);
        when(paymentGatewayClient.refund(eq("order_ABC123"), any(), eq("INR"), anyString()))
                .thenReturn(RefundResult.succeeded("rfnd_1"));
        when(creditService.revokeGrantForTransaction("txn-1")).thenReturn("Removed 100 of 100 CONTACT_REVEAL credits (balance now 0).");

        RefundResponse response = opsPaymentService.refund("ops-1", "txn-1", refundRequest(DomainEnums.RefundMode.GATEWAY));

        assertThat(response.getStatus()).isEqualTo(DomainEnums.RefundStatus.SUCCEEDED);
        assertThat(response.getGatewayReference()).isEqualTo("rfnd_1");
        assertThat(response.getAmount().value()).isEqualByComparingTo("499.00");
        assertThat(response.getEntitlementOutcome()).contains("Removed 100");
        verify(auditLogService).record(eq("ops-1"), eq(DomainEnums.AuditAction.PAYMENT_REFUNDED), any(), eq("txn-1"), anyString());
        // the sale the purchase posted is reversed for the stored refund, keyed by its id
        verify(saleReversals).recordRefund(org.mockito.ArgumentMatchers.argThat(r -> "refund-1".equals(r.getId())),
                org.mockito.ArgumentMatchers.argThat(t -> "txn-1".equals(t.getId())));
    }

    @Test
    void refundOfASubscriptionCancelsThatSubscription() {
        when(paymentTransactionService.findOrThrow("txn-1"))
                .thenReturn(transaction(DomainEnums.PaymentStatus.SUCCEEDED, DomainEnums.PaymentTransactionType.SUBSCRIPTION));
        when(paymentGatewayClientResolver.resolve(any())).thenReturn(paymentGatewayClient);
        when(paymentGatewayClient.refund(anyString(), any(), anyString(), anyString()))
                .thenReturn(RefundResult.succeeded("rfnd_1"));
        when(subscriptionService.revokeForTransaction("txn-1", "profile-1"))
                .thenReturn("Cancelled the Premium Monthly subscription bought with this payment.");

        RefundResponse response = opsPaymentService.refund("ops-1", "txn-1", refundRequest(DomainEnums.RefundMode.GATEWAY));

        assertThat(response.getEntitlementOutcome()).contains("Premium Monthly");
        verify(creditService, never()).revokeGrantForTransaction(anyString());
    }

    /**
     * The ordering that matters: if the gateway refuses, the customer must keep what they
     * paid for. Reversing first would strip their credits over a refund that never happened.
     */
    @Test
    void aGatewayRefusalLeavesEntitlementsAndRecordsNoRefund() {
        when(paymentTransactionService.findOrThrow("txn-1"))
                .thenReturn(transaction(DomainEnums.PaymentStatus.SUCCEEDED, DomainEnums.PaymentTransactionType.CREDIT_PACK));
        when(paymentGatewayClientResolver.resolve(any())).thenReturn(paymentGatewayClient);
        when(paymentGatewayClient.refund(anyString(), any(), anyString(), anyString()))
                .thenThrow(new IllegalStateException("gateway said no"));

        assertThatThrownBy(() -> opsPaymentService.refund("ops-1", "txn-1", refundRequest(DomainEnums.RefundMode.GATEWAY)))
                .isInstanceOf(IllegalStateException.class);

        verify(creditService, never()).revokeGrantForTransaction(anyString());
        verify(refundRepository, never()).save(any());
        verify(auditLogService, never()).record(anyString(), any(), any(), anyString(), anyString());
        // a refund that never happened reverses no sale
        verify(saleReversals, never()).recordRefund(any(), any());
    }

    /** The route for a gateway with no refund integration - reverses and records, calls nothing. */
    @Test
    void aManualRefundReversesEntitlementsWithoutCallingTheGateway() {
        when(paymentTransactionService.findOrThrow("txn-1"))
                .thenReturn(transaction(DomainEnums.PaymentStatus.SUCCEEDED, DomainEnums.PaymentTransactionType.CREDIT_PACK));
        when(creditService.revokeGrantForTransaction("txn-1")).thenReturn("Removed 100 of 100 CONTACT_REVEAL credits (balance now 0).");
        PaymentRefundRequest request = refundRequest(DomainEnums.RefundMode.MANUAL);
        request.setExternalReference("dashboard-refund-77");

        RefundResponse response = opsPaymentService.refund("ops-1", "txn-1", request);

        assertThat(response.getStatus()).isEqualTo(DomainEnums.RefundStatus.SUCCEEDED);
        assertThat(response.getGatewayReference()).isEqualTo("dashboard-refund-77");
        verify(paymentGatewayClientResolver, never()).resolve(any());
    }

    @Test
    void refundRejectsAPaymentThatNeverSucceeded() {
        when(paymentTransactionService.findOrThrow("txn-1"))
                .thenReturn(transaction(DomainEnums.PaymentStatus.PENDING, DomainEnums.PaymentTransactionType.CREDIT_PACK));

        assertThatThrownBy(() -> opsPaymentService.refund("ops-1", "txn-1", refundRequest(DomainEnums.RefundMode.GATEWAY)))
                .isInstanceOf(InvalidRefundException.class);
    }

    @Test
    void refundRejectsMoreThanWasCharged() {
        when(paymentTransactionService.findOrThrow("txn-1"))
                .thenReturn(transaction(DomainEnums.PaymentStatus.SUCCEEDED, DomainEnums.PaymentTransactionType.CREDIT_PACK));
        PaymentRefundRequest request = refundRequest(DomainEnums.RefundMode.MANUAL);
        request.setAmount(Money.of(new BigDecimal("500.00"), "INR"));

        assertThatThrownBy(() -> opsPaymentService.refund("ops-1", "txn-1", request))
                .isInstanceOf(InvalidRefundException.class);
    }

    @Test
    void refundRejectsASecondRefundOnTheSamePayment() {
        when(paymentTransactionService.findOrThrow("txn-1"))
                .thenReturn(transaction(DomainEnums.PaymentStatus.SUCCEEDED, DomainEnums.PaymentTransactionType.CREDIT_PACK));
        when(refundRepository.findByPaymentTransactionId("txn-1"))
                .thenReturn(Optional.of(Refund.builder().id("refund-1").build()));

        assertThatThrownBy(() -> opsPaymentService.refund("ops-1", "txn-1", refundRequest(DomainEnums.RefundMode.GATEWAY)))
                .isInstanceOf(RefundAlreadyIssuedException.class);
    }
}
