package com.rider.dispatchservice.dispatch.repository;

import com.rider.dispatchservice.dispatch.model.DispatchSearchEntity;
import com.rider.dispatchservice.dispatch.model.DispatchSearchStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Persistence for {@code dispatch_search}. Every state change is a conditional update whose
 * affected-row count tells the caller whether it won, so concurrent workers never both succeed.
 */
public interface DispatchSearchRepository extends JpaRepository<DispatchSearchEntity, String> {

    /**
     * ACTIVE searches that may be ready for their next round: not waiting out a retry delay, and with no unanswered
     * offer created since {@code offerCutoff}. This only narrows the candidates; {@code DispatchService#continueSearch}
     * still makes the decision.
     */
    @Query("SELECT s FROM DispatchSearchEntity s "
            + "WHERE s.status = com.rider.dispatchservice.dispatch.model.DispatchSearchStatus.ACTIVE "
            + "AND (s.nextRoundAt IS NULL OR s.nextRoundAt <= :now) "
            + "AND NOT EXISTS (SELECT 1 FROM DriverRideRequestEventEntity o WHERE o.rideId = s.rideId "
            + "AND o.eventType = com.rider.dispatchservice.driver.model.RideRequestEventType.OFFERED "
            + "AND o.createdAt >= :offerCutoff "
            + "AND NOT EXISTS (SELECT 1 FROM DriverRideRequestEventEntity a "
            + "WHERE a.rideId = o.rideId AND a.driverId = o.driverId "
            + "AND a.eventType <> com.rider.dispatchservice.driver.model.RideRequestEventType.OFFERED))")
    List<DispatchSearchEntity> findDueForNextRound(@Param("now") LocalDateTime now,
                                                   @Param("offerCutoff") LocalDateTime offerCutoff);

    /**
     * Creates the row only if none exists for the ride. Two concurrent inserts for the same ride
     * make the loser fail with a unique-key violation, which callers translate to a conflict.
     *
     * @param tenantId organization of the ride, null for none
     * @param cityCode operating-city code of the ride, null when it is in no known city
     * @return 1 if inserted, 0 if a row already existed
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            INSERT INTO dispatch_search (ride_id, status, round_no, radius_index, requested_radius_km,
                pickup_lat, pickup_lng, vehicle_type, assigned_driver_id, next_round_at, started_at, updated_at, tenant_id,
                city_code)
            SELECT CAST(:rideId AS VARCHAR(255)), CAST(:status AS VARCHAR(32)), 0, 0,
                CAST(:requestedRadiusKm AS DOUBLE PRECISION), CAST(:pickupLat AS DOUBLE PRECISION),
                CAST(:pickupLng AS DOUBLE PRECISION), CAST(:vehicleType AS VARCHAR(255)),
                CAST(:assignedDriverId AS VARCHAR(255)), NULL, CAST(:now AS TIMESTAMP), CAST(:now AS TIMESTAMP),
                CAST(:tenantId AS VARCHAR(64)), CAST(:cityCode AS VARCHAR(20))
            WHERE NOT EXISTS (SELECT 1 FROM dispatch_search WHERE ride_id = :rideId)
            """, nativeQuery = true)
    int insertIfAbsent(@Param("rideId") String rideId, @Param("status") String status,
                       @Param("requestedRadiusKm") Double requestedRadiusKm,
                       @Param("pickupLat") Double pickupLat, @Param("pickupLng") Double pickupLng,
                       @Param("vehicleType") String vehicleType,
                       @Param("assignedDriverId") String assignedDriverId,
                       @Param("now") LocalDateTime now, @Param("tenantId") String tenantId,
                       @Param("cityCode") String cityCode);

    /**
     * Claims the ride for a driver: ACTIVE to ASSIGNED.
     *
     * @return 1 if this caller won the ride, 0 if it was not ACTIVE
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE DispatchSearchEntity s SET s.status = com.rider.dispatchservice.dispatch.model.DispatchSearchStatus.ASSIGNED, "
            + "s.assignedDriverId = :driverId, s.updatedAt = :now "
            + "WHERE s.rideId = :rideId AND s.status = com.rider.dispatchservice.dispatch.model.DispatchSearchStatus.ACTIVE")
    int claimForAssignment(@Param("rideId") String rideId, @Param("driverId") String driverId,
                           @Param("now") LocalDateTime now);

    /**
     * Claims the next round: bumps the round counter only if it still equals {@code expectedRound}.
     *
     * @return 1 if this caller owns the round, 0 if another worker advanced it first
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE DispatchSearchEntity s SET s.roundNo = s.roundNo + 1, s.nextRoundAt = NULL, s.updatedAt = :now "
            + "WHERE s.rideId = :rideId AND s.roundNo = :expectedRound "
            + "AND s.status = com.rider.dispatchservice.dispatch.model.DispatchSearchStatus.ACTIVE")
    int claimRound(@Param("rideId") String rideId, @Param("expectedRound") int expectedRound,
                   @Param("now") LocalDateTime now);

    /**
     * Gives back a round claimed by {@link #claimRound} when the round could not run because a
     * downstream was unavailable: the round counter goes back so the outage does not use up one of
     * the search's rounds, and the retry delay is set so the sweeper tries again shortly.
     *
     * @return 1 if the claim was undone, 0 if the search had moved on
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE DispatchSearchEntity s SET s.roundNo = s.roundNo - 1, s.radiusIndex = :radiusIndex, "
            + "s.nextRoundAt = :nextRoundAt, s.updatedAt = :now "
            + "WHERE s.rideId = :rideId AND s.roundNo = :claimedRound "
            + "AND s.status = com.rider.dispatchservice.dispatch.model.DispatchSearchStatus.ACTIVE")
    int deferRound(@Param("rideId") String rideId, @Param("claimedRound") int claimedRound,
                   @Param("radiusIndex") int radiusIndex, @Param("nextRoundAt") LocalDateTime nextRoundAt,
                   @Param("now") LocalDateTime now);

    /** Records the radius step reached and when to retry if the round offered nobody. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE DispatchSearchEntity s SET s.radiusIndex = :radiusIndex, s.nextRoundAt = :nextRoundAt, "
            + "s.updatedAt = :now WHERE s.rideId = :rideId")
    int recordProgress(@Param("rideId") String rideId, @Param("radiusIndex") int radiusIndex,
                       @Param("nextRoundAt") LocalDateTime nextRoundAt, @Param("now") LocalDateTime now);

    /**
     * Moves an ACTIVE search to a terminal status.
     *
     * @return 1 if it was ACTIVE and is now closed, 0 otherwise
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE DispatchSearchEntity s SET s.status = :status, s.updatedAt = :now "
            + "WHERE s.rideId = :rideId AND s.status = com.rider.dispatchservice.dispatch.model.DispatchSearchStatus.ACTIVE")
    int close(@Param("rideId") String rideId, @Param("status") DispatchSearchStatus status,
              @Param("now") LocalDateTime now);
}
