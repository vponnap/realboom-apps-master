package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface SpringDataCreditPackJpaRepository extends JpaRepository<CreditPackEntity, String> {
    List<CreditPackEntity> findByActiveTrue();
}
