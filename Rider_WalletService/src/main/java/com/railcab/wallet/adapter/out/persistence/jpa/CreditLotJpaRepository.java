package com.railcab.wallet.adapter.out.persistence.jpa;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/** Spring Data access to {@code credit_lot}. */
interface CreditLotJpaRepository extends JpaRepository<CreditLotEntity, UUID> {

    @Query("select l from CreditLotEntity l where l.customerAccountId = :account and l.remainingAmount > 0 "
            + "order by l.createdAt, l.seq")
    List<CreditLotEntity> findOpenOldestFirst(@Param("account") UUID account, Pageable page);

    @Query("select l from CreditLotEntity l where l.sourceJournalId = :journal order by l.seq")
    List<CreditLotEntity> findBySourceJournal(@Param("journal") UUID journal);
}
