package com.railcab.reports.execution.queue.repository.jpa;

import java.time.Instant;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.railcab.reports.execution.queue.persistence.jpa.ReportLockEntity;

public interface ReportLockJpaSpringRepository extends JpaRepository<ReportLockEntity, String> {

    @Modifying
    @Query("DELETE FROM ReportLockEntity l WHERE l.lockKey = :key AND l.expiresAt <= :now")
    int deleteExpired(@Param("key") String key, @Param("now") Instant now);

    @Modifying
    @Query(value = "INSERT INTO report_lock (lock_key, created_at, expires_at) VALUES (:key, :now, :expiresAt) "
            + "ON CONFLICT (lock_key) DO NOTHING", nativeQuery = true)
    int insertIfFree(@Param("key") String key, @Param("now") Instant now, @Param("expiresAt") Instant expiresAt);
}
