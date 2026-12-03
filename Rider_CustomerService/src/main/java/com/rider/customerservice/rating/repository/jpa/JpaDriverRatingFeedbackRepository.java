package com.rider.customerservice.rating.repository.jpa;

import com.rider.customerservice.rating.entity.DriverRatingFeedbackEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

/** Spring Data JPA binding for {@code user_feedbacks}. Not injected directly — see {@link DriverRatingFeedbackRepositoryImpl}. */
interface JpaDriverRatingFeedbackRepository extends JpaRepository<DriverRatingFeedbackEntity, String> {

    List<DriverRatingFeedbackEntity> findByCustomerId(String customerId);

    List<DriverRatingFeedbackEntity> findByDriverId(String driverId);

    List<DriverRatingFeedbackEntity> findTop200ByDriverIdOrderByCreatedAtDesc(String driverId);

    @Query("select count(f) from DriverRatingFeedbackEntity f where f.driverId = :driverId"
            + " and (:unrestricted = true or f.tenantId is null or f.tenantId = :tenantId)")
    long countByDriverId(@Param("driverId") String driverId, @Param("unrestricted") boolean unrestricted,
                         @Param("tenantId") String tenantId);

    List<DriverRatingFeedbackEntity> findByRideId(String rideId);

    void deleteByCustomerId(String customerId);

    @Query("select avg(f.rating) from DriverRatingFeedbackEntity f where f.driverId = :driverId"
            + " and (:unrestricted = true or f.tenantId is null or f.tenantId = :tenantId)")
    Double averageRatingForDriver(@Param("driverId") String driverId, @Param("unrestricted") boolean unrestricted,
                                  @Param("tenantId") String tenantId);

    /** Rows of [driverId (String), avg rating (Double), count (Long)]. */
    @Query("select f.driverId, avg(f.rating), count(f) from DriverRatingFeedbackEntity f"
            + " where f.driverId in :driverIds"
            + " and (:unrestricted = true or f.tenantId is null or f.tenantId = :tenantId)"
            + " group by f.driverId")
    List<Object[]> aggregateByDriverIds(@Param("driverIds") Collection<String> driverIds,
                                        @Param("unrestricted") boolean unrestricted,
                                        @Param("tenantId") String tenantId);
}
