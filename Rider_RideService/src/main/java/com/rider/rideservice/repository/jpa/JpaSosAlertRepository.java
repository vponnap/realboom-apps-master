package com.rider.rideservice.repository.jpa;

import com.rider.rideservice.entity.SosAlertEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

/** Spring Data JPA binding for {@code sos_alerts}. Not injected directly — see {@link SosAlertRepositoryImpl}. */
interface JpaSosAlertRepository extends JpaRepository<SosAlertEntity, String>, JpaSpecificationExecutor<SosAlertEntity> {

    List<SosAlertEntity> findByStatusAndCreatedAtBefore(String status, LocalDateTime before);

    List<SosAlertEntity> findAllByOrderByCreatedAtDesc();

    @Query(value = "select s from SosAlertEntity s where (:status is null or s.status = :status) and (:userType is null or s.userType = :userType) order by s.createdAt desc",
            countQuery = "select count(s) from SosAlertEntity s where (:status is null or s.status = :status) and (:userType is null or s.userType = :userType)")
    Page<SosAlertEntity> search(@Param("status") String status, @Param("userType") String userType, Pageable pageable);
}
