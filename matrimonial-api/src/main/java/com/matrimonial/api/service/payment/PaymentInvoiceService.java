package com.matrimonial.api.service.payment;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.PaymentTransactionResponse;
import com.matrimonial.api.exception.PaymentTransactionAccessDeniedException;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.util.InMemoryPaginator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

/**
 * Read side of the payment lifecycle - the customer's own receipts. Composed from the
 * existing transaction and catalog services rather than a denormalized invoice store, the
 * same way the data export is assembled.
 *
 * A single-transaction read goes through PaymentTransactionService.refreshStatus, so
 * opening a receipt is also what resolves a checkout the customer walked away from: the
 * gateway is re-asked, and a long-abandoned attempt settles as EXPIRED. The list read
 * deliberately does not, so paging through history never fans out into one gateway call
 * per row.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentInvoiceService {

    private final ProfileService profileService;
    private final PaymentTransactionService paymentTransactionService;
    private final SubscriptionPlanService subscriptionPlanService;
    private final CreditPackService creditPackService;

    public Page<PaymentTransactionResponse> getMyPayments(String userId, Pageable pageable) {
        Profile profile = profileService.findOwnProfileOrThrow(userId);
        List<PaymentTransactionResponse> all = paymentTransactionService.history(profile.getId()).stream()
                .map(this::toResponse)
                .toList();
        return InMemoryPaginator.paginate(all, pageable,
                Comparator.comparing(PaymentTransactionResponse::getCreatedAt).reversed());
    }

    public PaymentTransactionResponse getMyPayment(String userId, String transactionId) {
        Profile profile = profileService.findOwnProfileOrThrow(userId);
        PaymentTransaction transaction = paymentTransactionService.findOrThrow(transactionId);
        if (!transaction.getProfileId().equals(profile.getId())) {
            throw new PaymentTransactionAccessDeniedException();
        }
        return toResponse(refreshedOrStored(transaction));
    }

    /**
     * Refreshing is best-effort on a *read*. A gateway that is unreachable, rate-limiting us
     * or answering with something unparseable must not make a receipt unreadable - the
     * customer still gets the record with its last known status, which is exactly what they
     * need in order to contact support about it. Fulfilment does not go through here:
     * confirmPurchase calls refreshStatus directly and still fails loudly, so a gateway
     * outage can never be mistaken for a completed payment.
     */
    private PaymentTransaction refreshedOrStored(PaymentTransaction transaction) {
        try {
            return paymentTransactionService.refreshStatus(transaction.getId());
        } catch (RuntimeException e) {
            log.warn("Could not refresh payment {} from gateway {}; serving the stored record",
                    transaction.getId(), transaction.getGatewayType(), e);
            return transaction;
        }
    }

    private PaymentTransactionResponse toResponse(PaymentTransaction transaction) {
        return PaymentTransactionResponse.builder()
                .id(transaction.getId())
                .type(transaction.getType())
                .referenceId(transaction.getReferenceId())
                .productName(resolveProductName(transaction))
                .amount(Money.ofNullable(transaction.getAmount(), transaction.getCurrency()))
                .status(transaction.getStatus())
                .gatewayType(transaction.getGatewayType())
                .gatewayReference(transaction.getGatewayReference())
                .createdAt(transaction.getCreatedAt())
                .updatedAt(transaction.getUpdatedAt())
                .build();
    }

    /**
     * A receipt for a plan/pack that has since been deleted still has to render - the charge
     * happened either way - so a missing product degrades to a null name rather than failing
     * the whole read.
     */
    private String resolveProductName(PaymentTransaction transaction) {
        try {
            return transaction.getType() == DomainEnums.PaymentTransactionType.SUBSCRIPTION
                    ? subscriptionPlanService.findByIdOrThrow(transaction.getReferenceId()).getName()
                    : creditPackService.findByIdOrThrow(transaction.getReferenceId()).getName();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
