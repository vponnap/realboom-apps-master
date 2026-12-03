package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.sales.MatrimonySaleEnums;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface SpringDataMatrimonySaleJpaRepository extends JpaRepository<MatrimonySaleEntity, String> {
    Optional<MatrimonySaleEntity> findByEventId(String eventId);

    @Query("select s from MatrimonySaleEntity s where s.status = :status and (s.nextAttemptAt is null or s.nextAttemptAt <= :now)")
    List<MatrimonySaleEntity> findDue(@Param("status") MatrimonySaleEnums.PostingStatus status, @Param("now") Instant now, Pageable pageable);
}
