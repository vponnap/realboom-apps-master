package com.matrimonial.api.service.payment;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.PaymentTransactionSearchCriteria;
import com.matrimonial.api.domain.Refund;
import com.matrimonial.api.dto.OpsPaymentTransactionResponse;
import com.matrimonial.api.dto.PaymentRefundRequest;
import com.matrimonial.api.dto.PaymentStatusOverrideRequest;
import com.matrimonial.api.dto.RefundResponse;
import com.matrimonial.api.exception.InvalidPaymentStatusOverrideException;
import com.matrimonial.api.exception.InvalidRefundException;
import com.matrimonial.api.exception.RefundAlreadyIssuedException;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.RefundRepository;
import com.matrimonial.api.service.ops.AuditLogService;
import com.matrimonial.api.service.payment.gateway.PaymentGatewayClientResolver;
import com.matrimonial.api.service.payment.gateway.RefundResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

/**
 * The ops-side view of the payment lifecycle: search every customer's transactions, settle a
 * stuck one against the gateway, override a status by hand, and issue refunds.
 *
 * Everything here that changes state writes an AuditLog entry, because all of it is a human
 * reaching into money that has already moved.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OpsPaymentService {

    private final PaymentTransactionRepository paymentTransactionRepository;
    private final PaymentTransactionService paymentTransactionService;
    private final RefundRepository refundRepository;
    private final PaymentGatewayClientResolver paymentGatewayClientResolver;
    private final SubscriptionPlanService subscriptionPlanService;
    private final CreditPackService creditPackService;
    private final SubscriptionService subscriptionService;
    private final CreditService creditService;
    private final ProfileRepository profileRepository;
    private final AuditLogService auditLogService;
    private final com.matrimonial.api.service.sales.MatrimonySaleReversalService saleReversals;

    public Page<OpsPaymentTransactionResponse> search(PaymentTransactionSearchCriteria criteria, Pageable pageable) {
        return paymentTransactionRepository.search(criteria, pageable).map(this::toResponse);
    }

    public OpsPaymentTransactionResponse get(String transactionId) {
        return toResponse(paymentTransactionService.findOrThrow(transactionId));
    }

    /**
     * Re-asks the gateway what really happened. Unlike the customer-facing read, a failure
     * here is surfaced rather than swallowed - ops asked a direct question and deserves the
     * real answer, including "the gateway is unreachable".
     */
    public OpsPaymentTransactionResponse recheck(String transactionId) {
        return toResponse(paymentTransactionService.refreshStatus(transactionId));
    }

    /**
     * The escape hatch for a transaction the gateway reports wrongly or not at all.
     *
     * This grants or removes paid entitlements on a human's say-so, so it is deliberately
     * awkward: a reason is mandatory, the target status must be terminal (an override into
     * PENDING would just be undone by the next gateway check), and it refuses to "override" a
     * status to the value it already has. It never touches entitlements itself - flipping a
     * transaction to SUCCEEDED makes it *confirmable*, and the customer's own confirm (or a
     * refund) still does the granting, so there stays exactly one code path that hands out
     * what was paid for.
     */
    public OpsPaymentTransactionResponse overrideStatus(String actorUserId, String transactionId,
                                                         PaymentStatusOverrideRequest request) {
        PaymentTransaction transaction = paymentTransactionService.findOrThrow(transactionId);
        DomainEnums.PaymentStatus target = request.getStatus();

        if (!PaymentTransactionService.isTerminal(target)) {
            throw new InvalidPaymentStatusOverrideException(
                    "A manual override must set a final status (SUCCEEDED, FAILED, CANCELLED or EXPIRED); "
                            + target + " would be overwritten by the next gateway check");
        }
        if (transaction.getStatus() == target) {
            throw new InvalidPaymentStatusOverrideException("This payment is already " + target);
        }

        DomainEnums.PaymentStatus previous = transaction.getStatus();
        transaction.setStatus(target);
        transaction.setUpdatedAt(Instant.now());
        PaymentTransaction saved = paymentTransactionRepository.save(transaction);

        auditLogService.record(actorUserId, DomainEnums.AuditAction.PAYMENT_STATUS_OVERRIDDEN,
                DomainEnums.AuditEntityType.PAYMENT_TRANSACTION, transactionId,
                "%s -> %s. Reason: %s".formatted(previous, target, request.getReason()));
        log.warn("Payment {} manually overridden {} -> {} by ops user {}", transactionId, previous, target, actorUserId);

        return toResponse(saved);
    }

    /**
     * Sends money back and reverses what it bought.
     *
     * Ordering is deliberate: the gateway moves first (or, for a MANUAL refund, ops states it
     * already has), and only a refund that actually happened reverses entitlements. Doing it
     * the other way round would strip a customer's credits on a refund the gateway then
     * refused. The PaymentTransaction itself stays SUCCEEDED - the charge really did occur,
     * and the Refund row is what records the reversal.
     */
    public RefundResponse refund(String actorUserId, String transactionId, PaymentRefundRequest request) {
        PaymentTransaction transaction = paymentTransactionService.findOrThrow(transactionId);

        if (transaction.getStatus() != DomainEnums.PaymentStatus.SUCCEEDED) {
            throw new InvalidRefundException("Only a succeeded payment can be refunded; this one is "
                    + transaction.getStatus());
        }
        if (refundRepository.findByPaymentTransactionId(transactionId).isPresent()) {
            throw new RefundAlreadyIssuedException();
        }

        BigDecimal amount = Optional.ofNullable(Money.valueOf(request.getAmount())).orElse(transaction.getAmount());
        if (request.getAmount() != null && transaction.getCurrency() != null
                && !request.getAmount().code().equalsIgnoreCase(transaction.getCurrency())) {
            throw new InvalidRefundException("A refund must be in the %s the payment was charged in".formatted(transaction.getCurrency()));
        }
        if (amount.signum() <= 0) {
            throw new InvalidRefundException("A refund amount must be greater than zero");
        }
        if (amount.compareTo(transaction.getAmount()) > 0) {
            throw new InvalidRefundException("A refund cannot exceed the %s %s that was charged"
                    .formatted(transaction.getCurrency(), transaction.getAmount().toPlainString()));
        }

        // Offline money went back by hand too, so it can only ever be recorded, never sent through a gateway.
        RefundResult result = request.getMode() == DomainEnums.RefundMode.MANUAL
                || transaction.getGatewayType() == DomainEnums.PaymentGatewayType.OFFLINE
                ? new RefundResult(request.getExternalReference(), DomainEnums.RefundStatus.SUCCEEDED)
                : paymentGatewayClientResolver.resolve(transaction.getGatewayType())
                        .refund(transaction.getGatewayReference(), amount, transaction.getCurrency(), request.getReason());

        String entitlementOutcome = reverseEntitlements(transaction);

        Instant now = Instant.now();
        Refund refund = refundRepository.save(Refund.builder()
                .paymentTransactionId(transactionId)
                .profileId(transaction.getProfileId())
                .amount(amount)
                .currency(transaction.getCurrency())
                .status(result.status())
                .issuedByUserId(actorUserId)
                .reason(request.getReason())
                .gatewayReference(result.gatewayReference())
                .entitlementOutcome(entitlementOutcome)
                .createdAt(now)
                .updatedAt(now)
                .build());

        auditLogService.record(actorUserId, DomainEnums.AuditAction.PAYMENT_REFUNDED,
                DomainEnums.AuditEntityType.PAYMENT_TRANSACTION, transactionId,
                "%s %s refunded (%s). Reason: %s. %s".formatted(transaction.getCurrency(), amount.toPlainString(),
                        request.getMode(), request.getReason(), entitlementOutcome));

        // The sale this purchase posted (if any) is given back in the ledger too, in proportion; never undoes the refund.
        saleReversals.recordRefund(refund, transaction);

        return toResponse(refund);
    }

    /** A profile's own payments, for the ops customer view - newest first, no gateway calls. */
    public java.util.List<OpsPaymentTransactionResponse> getForProfile(String profileId) {
        return paymentTransactionRepository.findByProfileIdOrderByCreatedAtDesc(profileId).stream()
                .map(this::toResponse)
                .toList();
    }

    private String reverseEntitlements(PaymentTransaction transaction) {
        if (transaction.getType() == DomainEnums.PaymentTransactionType.ONBOARDING_FEE) {
            return "An onboarding fee grants no credits or plan, so there was nothing to take back.";
        }
        return transaction.getType() == DomainEnums.PaymentTransactionType.SUBSCRIPTION
                ? subscriptionService.revokeForTransaction(transaction.getId(), transaction.getProfileId())
                : creditService.revokeGrantForTransaction(transaction.getId());
    }

    private OpsPaymentTransactionResponse toResponse(PaymentTransaction transaction) {
        Optional<Refund> refund = refundRepository.findByPaymentTransactionId(transaction.getId());
        return OpsPaymentTransactionResponse.builder()
                .id(transaction.getId())
                .profileId(transaction.getProfileId())
                .customerName(resolveCustomerName(transaction.getProfileId()))
                .type(transaction.getType())
                .referenceId(transaction.getReferenceId())
                .productName(resolveProductName(transaction))
                .amount(Money.ofNullable(transaction.getAmount(), transaction.getCurrency()))
                .status(transaction.getStatus())
                .gatewayType(transaction.getGatewayType())
                .gatewayReference(transaction.getGatewayReference())
                .createdAt(transaction.getCreatedAt())
                .updatedAt(transaction.getUpdatedAt())
                .refund(refund.map(this::toResponse).orElse(null))
                .build();
    }

    private RefundResponse toResponse(Refund refund) {
        return RefundResponse.builder()
                .id(refund.getId())
                .paymentTransactionId(refund.getPaymentTransactionId())
                .amount(Money.ofNullable(refund.getAmount(), refund.getCurrency()))
                .status(refund.getStatus())
                .issuedByUserId(refund.getIssuedByUserId())
                .reason(refund.getReason())
                .gatewayReference(refund.getGatewayReference())
                .entitlementOutcome(refund.getEntitlementOutcome())
                .failureReason(refund.getFailureReason())
                .createdAt(refund.getCreatedAt())
                .build();
    }

    /**
     * A payment console is useless if every row is an opaque id, so the customer's name is
     * resolved for display. A deleted or missing profile degrades to null rather than failing
     * the search - the payment still has to be visible.
     */
    private String resolveCustomerName(String profileId) {
        return profileRepository.findById(profileId).map(Profile::getFullName).orElse(null);
    }

    private String resolveProductName(PaymentTransaction transaction) {
        if (transaction.getType() == DomainEnums.PaymentTransactionType.ONBOARDING_FEE) {
            return "Onboarding fee";
        }
        try {
            return transaction.getType() == DomainEnums.PaymentTransactionType.SUBSCRIPTION
                    ? subscriptionPlanService.findByIdOrThrow(transaction.getReferenceId()).getName()
                    : creditPackService.findByIdOrThrow(transaction.getReferenceId()).getName();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
