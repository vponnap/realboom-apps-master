package com.rider.driverearningsservice.payout.repository;

import com.rider.driverearningsservice.payout.entity.DriverPayoutEntity;

import java.math.BigDecimal;
import java.util.List;

/**
 * Persistence port for {@code DriverPayoutEntity} — database-agnostic by design.
 * The actual Spring Data JPA binding lives in {@code jpa.DriverPayoutRepositoryImpl}.
 */
public interface DriverPayoutRepository {

    DriverPayoutEntity save(DriverPayoutEntity payout);

    boolean existsByDriverIdAndStatus(String driverId, String status);

    List<DriverPayoutEntity> findTop50ByDriverIdOrderByRequestedAtDesc(String driverId);

    BigDecimal sumCompletedAmountByDriverId(String driverId);

    /** The staff list of the caller's organization, newest first; {@code status} null means every status. */
    org.springframework.data.domain.Page<DriverPayoutEntity> findForStaff(String status, int page, int size);

    /** One payout of the caller's organization. */
    java.util.Optional<DriverPayoutEntity> findById(String id);

    /** Moves the payout from {@code from} to {@code to}; 0 when it was not in {@code from} (processed by someone else). */
    int process(String id, String from, String to, String utr, String note, java.time.LocalDateTime at);
}
