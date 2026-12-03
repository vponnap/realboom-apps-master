package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

interface SpringDataCreditGrantJpaRepository extends JpaRepository<CreditGrantEntity, String> {
    Optional<CreditGrantEntity> findByPaymentTransactionId(String paymentTransactionId);
}
