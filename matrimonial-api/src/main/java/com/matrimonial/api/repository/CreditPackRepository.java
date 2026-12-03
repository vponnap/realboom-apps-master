package com.matrimonial.api.repository;

import com.matrimonial.api.domain.CreditPack;

import java.util.List;
import java.util.Optional;

public interface CreditPackRepository {
    CreditPack save(CreditPack pack);

    Optional<CreditPack> findById(String id);

    List<CreditPack> findAll();

    List<CreditPack> findByActiveTrue();
}
