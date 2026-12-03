package com.matrimonial.api.repository;

import com.matrimonial.api.domain.CreditBalance;
import com.matrimonial.api.domain.DomainEnums;

import java.util.List;
import java.util.Optional;

public interface CreditBalanceRepository {
    CreditBalance save(CreditBalance balance);

    Optional<CreditBalance> findByProfileIdAndCreditType(String profileId, DomainEnums.CreditType creditType);

    List<CreditBalance> findByProfileId(String profileId);
}
