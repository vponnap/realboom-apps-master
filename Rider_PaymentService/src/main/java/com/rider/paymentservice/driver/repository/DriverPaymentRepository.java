package com.rider.paymentservice.driver.repository;

import com.rider.paymentservice.driver.model.DriverPayment;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Database-agnostic persistence port for {@code driver_payments}. Implementations
 * (e.g. {@code jpa.DriverPaymentRepositoryImpl}) own the storage-specific details.
 */
public interface DriverPaymentRepository {

    DriverPayment save(DriverPayment payment);

    List<DriverPayment> findByDriverIdOrderByCreatedAtDesc(String driverId);

    Optional<DriverPayment> findByRideId(String rideId);

    List<DriverPayment> findByDriverIdAndRideId(String driverId, String rideId);

    /** The oldest records (of every organization) still waiting for their ride's fare split, created after {@code since}. */
    List<DriverPayment> findPendingSplit(LocalDateTime since, int limit);

    /** DriverIncentiveService's TRIP_COUNT rule: real weekly trip count for a driver. */
    long countByDriverIdAndCreatedAtBetween(String driverId, LocalDateTime start, LocalDateTime end);
}
