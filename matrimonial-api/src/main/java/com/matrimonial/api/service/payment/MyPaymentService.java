package com.matrimonial.api.service.payment;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.PaymentTransactionResponse;
import com.matrimonial.api.exception.PaymentTransactionAccessDeniedException;
import com.matrimonial.api.service.profile.ProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * A member's own payment receipts: the list of what they paid (or tried to), and one payment re-checked with the gateway, which
 * is also what settles a checkout they walked away from. Fulfilment stays with the credit and subscription services.
 */
@Service
@RequiredArgsConstructor
public class MyPaymentService {

    private static final String ONBOARDING_FEE_NAME = "Onboarding fee";

    private final ProfileService profileService;
    private final PaymentTransactionService paymentTransactionService;
    private final SubscriptionPlanService subscriptionPlanService;
    private final CreditPackService creditPackService;

    /** Newest first. A member's own history is small, so it is paged here rather than in the database. */
    public Page<PaymentTransactionResponse> list(String userId, Pageable pageable) {
        Profile profile = profileService.findOwnProfileOrThrow(userId);
        List<PaymentTransaction> all = paymentTransactionService.history(profile.getId());
        int from = (int) Math.min(pageable.getOffset(), all.size());
        int to = Math.min(from + pageable.getPageSize(), all.size());
        List<PaymentTransactionResponse> content = all.subList(from, to).stream().map(this::toResponse).toList();
        return new PageImpl<>(content, pageable, all.size());
    }

    /** Asks the gateway for the live status first, so a late payment still shows as paid. */
    public PaymentTransactionResponse get(String userId, String transactionId) {
        Profile profile = profileService.findOwnProfileOrThrow(userId);
        PaymentTransaction transaction = paymentTransactionService.refreshStatus(transactionId);
        if (!profile.getId().equals(transaction.getProfileId())) {
            throw new PaymentTransactionAccessDeniedException();
        }
        return toResponse(transaction);
    }

    private PaymentTransactionResponse toResponse(PaymentTransaction transaction) {
        return PaymentTransactionResponse.builder()
                .id(transaction.getId())
                .type(transaction.getType())
                .referenceId(transaction.getReferenceId())
                .productName(productName(transaction))
                .amount(Money.ofNullable(transaction.getAmount(), transaction.getCurrency()))
                .status(transaction.getStatus())
                .gatewayType(transaction.getGatewayType())
                .gatewayReference(transaction.getGatewayReference())
                .createdAt(transaction.getCreatedAt())
                .updatedAt(transaction.getUpdatedAt())
                .build();
    }

    /** The plan or pack name as it reads today, or null when the product no longer exists. */
    private String productName(PaymentTransaction transaction) {
        if (transaction.getType() == DomainEnums.PaymentTransactionType.ONBOARDING_FEE) {
            return ONBOARDING_FEE_NAME;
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
