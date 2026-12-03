package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface SpringDataCreditBalanceJpaRepository extends JpaRepository<CreditBalanceEntity, String> {
    Optional<CreditBalanceEntity> findByProfileIdAndCreditType(String profileId, DomainEnums.CreditType creditType);

    List<CreditBalanceEntity> findByProfileId(String profileId);
}
