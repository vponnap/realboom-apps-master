package com.railcab.ims.valuation.repository.jpa;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.railcab.ims.valuation.persistence.jpa.AccountingPeriodEntity;

interface AccountingPeriodJpaSpringRepository extends JpaRepository<AccountingPeriodEntity, String> {

    @Query("SELECT p FROM AccountingPeriodEntity p WHERE p.legalEntityId = :legalEntityId "
            + "AND :date BETWEEN p.periodStart AND p.periodEnd")
    List<AccountingPeriodEntity> findByLegalEntityIdAndDate(@Param("legalEntityId") String legalEntityId,
            @Param("date") LocalDate date);
}
