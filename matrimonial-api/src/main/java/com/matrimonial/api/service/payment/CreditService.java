package com.matrimonial.api.service.payment;

import com.matrimonial.api.domain.CreditGrant;
import com.matrimonial.api.repository.CreditGrantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * What is left of matrimony's own credit packs and counters, which are retired: Rider_WalletService is the only
 * source of credits and debits (see service/wallet/WalletCreditService). Old credit_grants / credit_balances rows stay
 * for history but are never written again; pack purchase, confirm, balances and manual grants answer 410
 * CREDIT_PACKS_DISCONTINUED.
 */
@Service
@RequiredArgsConstructor
public class CreditService {

    private final CreditGrantRepository creditGrantRepository;

    /**
     * Outcome text stored on a Refund of a historical credit-pack payment. Matrimony credit counters are retired,
     * so nothing is taken back (and credit_balances is not written); the text says so for the ops record.
     */
    String revokeGrantForTransaction(String transactionId) {
        Optional<CreditGrant> grant = creditGrantRepository.findByPaymentTransactionId(transactionId);
        if (grant.isEmpty()) {
            return "No credits had been granted for this payment, so nothing was taken back.";
        }
        CreditGrant granted = grant.get();
        return "This payment had granted %d %s credits; matrimony credit counters are retired (credits are managed in the RealBoom wallet), so nothing was taken back."
                .formatted(granted.getCreditAmount(), granted.getCreditType().name());
    }
}
