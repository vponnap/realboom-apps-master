package com.rider.dispatchservice.driver.repository.jpa;

import com.rider.dispatchservice.driver.model.DriverOnlineSessionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** Spring Data JPA binding for {@code driver_online_session}. Not injected directly — see {@link DriverOnlineSessionRepositoryImpl}. */
interface JpaDriverOnlineSessionRepository extends JpaRepository<DriverOnlineSessionEntity, Long> {

    Optional<DriverOnlineSessionEntity> findFirstByDriverIdAndEndedAtIsNull(String driverId);

    @Query("SELECT s FROM DriverOnlineSessionEntity s WHERE s.driverId = :driverId AND s.startedAt < :to "
            + "AND (s.endedAt IS NULL OR s.endedAt > :from) ORDER BY s.startedAt")
    List<DriverOnlineSessionEntity> findOverlapping(@Param("driverId") String driverId,
                                                    @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
