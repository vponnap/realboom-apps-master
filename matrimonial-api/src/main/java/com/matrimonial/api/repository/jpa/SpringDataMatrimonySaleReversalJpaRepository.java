package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.sales.MatrimonySaleEnums;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface SpringDataMatrimonySaleReversalJpaRepository extends JpaRepository<MatrimonySaleReversalEntity, String> {
    Optional<MatrimonySaleReversalEntity> findByEventId(String eventId);

    List<MatrimonySaleReversalEntity> findBySaleEventId(String saleEventId);

    @Query("select r from MatrimonySaleReversalEntity r where r.status = :status and (r.nextAttemptAt is null or r.nextAttemptAt <= :now)")
    List<MatrimonySaleReversalEntity> findDue(@Param("status") MatrimonySaleEnums.ReversalStatus status, @Param("now") Instant now,
                                              Pageable pageable);
}
