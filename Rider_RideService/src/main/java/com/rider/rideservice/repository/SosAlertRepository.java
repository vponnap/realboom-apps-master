package com.rider.rideservice.repository;

import com.rider.rideservice.entity.SosAlertEntity;

import java.time.LocalDateTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

/**
 * Persistence port for the {@code sos_alerts} table. Database-agnostic; see
 * {@code jpa.SosAlertRepositoryImpl} for the current backing implementation.
 */
public interface SosAlertRepository {

    SosAlertEntity save(SosAlertEntity alert);

    List<SosAlertEntity> findByStatusAndCreatedAtBefore(String status, LocalDateTime before);

    List<SosAlertEntity> findAllByOrderByCreatedAtDesc();

    Optional<SosAlertEntity> findById(String id);

    /**
     * Operator list, newest first.
     *
     * @param status   status filter, null for all
     * @param userType CUSTOMER or DRIVER filter, null for all
     * @param pageable page and size
     * @return the page
     */
    Page<SosAlertEntity> search(String status, String userType, Pageable pageable);
}
