package com.matrimonial.api.service.payment;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.exception.InvalidCustomerActivationException;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

/**
 * The offline half of onboarding: money handed over in person (cash, UPI, bank transfer) rather than
 * through a gateway. It is recorded as an OFFLINE PaymentTransaction so it shows up in the Ops payments
 * console next to everything else, in two steps that mirror what really happens:
 *
 *   1. the agent collects it  -> PENDING   ("collected, not yet confirmed by Ops")
 *   2. Ops activates the customer -> SUCCEEDED ("offline settled")
 *
 * The customer is only activated at step 2, so an agent saying they collected money never unlocks anything
 * on its own.
 */
@Service
@RequiredArgsConstructor
public class OfflinePaymentService {

    private final PaymentTransactionRepository paymentTransactionRepository;

    /** Records money an agent says they collected; stays PENDING until Ops settles it on activation. */
    public PaymentTransaction recordCollected(String profileId, String collectedByUserId, BigDecimal amount, String currency,
                                              DomainEnums.OfflinePaymentMode mode, String reference) {
        if (amount == null || amount.signum() <= 0) {
            throw new InvalidCustomerActivationException("There is no onboarding fee to record");
        }
        if (mode == null) {
            throw new InvalidCustomerActivationException("Choose how the payment was received");
        }
        Instant now = Instant.now();
        return paymentTransactionRepository.save(PaymentTransaction.builder()
                .profileId(profileId)
                .type(DomainEnums.PaymentTransactionType.ONBOARDING_FEE)
                .referenceId(profileId)
                .amount(amount)
                .currency(currency)
                .status(DomainEnums.PaymentStatus.PENDING)
                .gatewayType(DomainEnums.PaymentGatewayType.OFFLINE)
                .gatewayReference(describe(mode, reference, collectedByUserId))
                .createdAt(now)
                .updatedAt(now)
                .build());
    }

    /** The collected-but-unconfirmed onboarding payment for a profile, if an agent recorded one. */
    public Optional<PaymentTransaction> findCollected(String profileId) {
        return paymentTransactionRepository.findByProfileIdOrderByCreatedAtDesc(profileId).stream()
                .filter(t -> t.getGatewayType() == DomainEnums.PaymentGatewayType.OFFLINE
                        && t.getType() == DomainEnums.PaymentTransactionType.ONBOARDING_FEE
                        && t.getStatus() == DomainEnums.PaymentStatus.PENDING)
                .findFirst();
    }

    /**
     * Ops confirms the money on activation. Settles the agent's pending record if there is one (using the
     * amount Ops actually received if it differs); otherwise - a customer who paid the team directly -
     * records a settled payment of the amount Ops entered, or the configured fee. Returns the settled
     * transaction, or empty when there was nothing to record (no amount and no profile to attach it to).
     */
    public Optional<PaymentTransaction> settle(String profileId, BigDecimal amountReceived, BigDecimal configuredFee,
                                               String currency, String opsReference) {
        Instant now = Instant.now();
        Optional<PaymentTransaction> collected = profileId == null ? Optional.empty() : findCollected(profileId);
        if (collected.isPresent()) {
            PaymentTransaction transaction = collected.get();
            if (amountReceived != null && amountReceived.signum() > 0) {
                transaction.setAmount(amountReceived);
            }
            transaction.setStatus(DomainEnums.PaymentStatus.SUCCEEDED);
            transaction.setGatewayReference(append(transaction.getGatewayReference(), "settled by ops: " + opsReference));
            transaction.setUpdatedAt(now);
            return Optional.of(paymentTransactionRepository.save(transaction));
        }

        BigDecimal amount = amountReceived != null && amountReceived.signum() > 0 ? amountReceived : configuredFee;
        if (profileId == null || amount == null || amount.signum() <= 0) {
            return Optional.empty();
        }
        return Optional.of(paymentTransactionRepository.save(PaymentTransaction.builder()
                .profileId(profileId)
                .type(DomainEnums.PaymentTransactionType.ONBOARDING_FEE)
                .referenceId(profileId)
                .amount(amount)
                .currency(currency)
                .status(DomainEnums.PaymentStatus.SUCCEEDED)
                .gatewayType(DomainEnums.PaymentGatewayType.OFFLINE)
                .gatewayReference("paid to the team; confirmed by ops: " + opsReference)
                .createdAt(now)
                .updatedAt(now)
                .build()));
    }

    private static String describe(DomainEnums.OfflinePaymentMode mode, String reference, String collectedByUserId) {
        String ref = reference != null && !reference.isBlank() ? reference.trim() : "no reference";
        return "%s - %s - collected by agent %s".formatted(mode, ref, collectedByUserId);
    }

    private static String append(String existing, String addition) {
        String value = existing == null || existing.isBlank() ? addition : existing + " | " + addition;
        return value.length() > 250 ? value.substring(0, 250) : value;
    }
}
