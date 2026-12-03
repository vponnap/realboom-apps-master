package com.railcab.ims.valuation;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Store-agnostic port. Implemented by {@code AccountingPeriodMongoRepositoryAdapter} or
 * {@code AccountingPeriodJpaRepositoryAdapter} depending on {@code railcab.ims.persistence.type}.
 */
public interface AccountingPeriodRepository {
    AccountingPeriod save(AccountingPeriod period);

    Optional<AccountingPeriod> findById(String id);

    Optional<AccountingPeriod> findByLegalEntityIdAndDate(String legalEntityId, LocalDate date);
}
