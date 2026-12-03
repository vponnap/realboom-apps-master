package com.matrimonial.api.repository;

import com.matrimonial.api.domain.CreditGrant;

import java.util.Optional;

public interface CreditGrantRepository {
    CreditGrant save(CreditGrant grant);

    Optional<CreditGrant> findByPaymentTransactionId(String paymentTransactionId);
}
