package com.railcab.ims.ledger.repository.jpa;

import java.util.Optional;

import org.springframework.stereotype.Repository;

import com.railcab.ims.ledger.ReasonCode;
import com.railcab.ims.ledger.ReasonCodeRepository;
import com.railcab.ims.ledger.persistence.jpa.ReasonCodeEntity;

/** Always active, regardless of {@code railcab.ims.persistence.type} — see {@link ReasonCode}'s class comment. */
@Repository
class ReasonCodeJpaRepositoryAdapter implements ReasonCodeRepository {

    private final ReasonCodeJpaSpringRepository springRepository;

    ReasonCodeJpaRepositoryAdapter(ReasonCodeJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public Optional<ReasonCode> findByCode(String code) {
        return springRepository.findById(code)
                .map(e -> ReasonCode.builder().code(e.getCode()).description(e.getDescription()).active(e.isActive()).build());
    }
}
