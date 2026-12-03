package com.rider.customerservice.rating.repository;

import com.rider.customerservice.rating.entity.DriverRatingFeedbackEntity;

import java.util.Collection;
import java.util.List;

/**
 * Database-agnostic persistence port for driver rating feedback. Implementations (e.g.
 * {@code jpa.DriverRatingFeedbackRepositoryImpl}) own the storage-specific details, so
 * callers can swap the backing store without touching the service layer.
 * <p>
 * Query methods findByCustomerId/findByDriverId/findTop200ByDriverIdOrderByCreatedAtDesc/
 * countByDriverId/deleteByCustomerId are ported verbatim from Rider_BookingsAPI's
 * feedback/repository/DriverRatingFeedbackRepositoryPort.java (and its JPA adapter).
 *
 * averageRatingForDriver is NEW — the monolith never computed an average (it only ever
 * listed/counted feedback rows), but this service needs it for
 * GET /drivers/{driverId}/ratings/summary, the future Dispatch-integration contract.
 */
public interface DriverRatingFeedbackRepository {

    DriverRatingFeedbackEntity save(DriverRatingFeedbackEntity feedback);

    List<DriverRatingFeedbackEntity> findByCustomerId(String customerId);

    List<DriverRatingFeedbackEntity> findByDriverId(String driverId);

    List<DriverRatingFeedbackEntity> findTop200ByDriverIdOrderByCreatedAtDesc(String driverId);

    long countByDriverId(String driverId);

    List<DriverRatingFeedbackEntity> findByRideId(String rideId);

    void deleteByCustomerId(String customerId);

    Double averageRatingForDriver(String driverId);

    /**
     * One GROUP BY query over {@code user_feedbacks}: per-driver average rating and row count for
     * the given driver ids. Drivers with no feedback rows are simply absent from the result.
     */
    List<DriverRatingAggregate> aggregateByDriverIds(Collection<String> driverIds);

    /** averageRating is null only if every matching row has a NULL rating. */
    record DriverRatingAggregate(String driverId, Double averageRating, long ratingCount) {
    }
}
