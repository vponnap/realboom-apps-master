package com.rider.dispatchservice.driver.repository.jpa;

import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Spring Data JPA binding for {@code drivers}. Not injected directly — see {@link DriverRepositoryImpl}. */
interface JpaDriverRepository extends JpaRepository<DriverEntity, String>, JpaSpecificationExecutor<DriverEntity> {

    List<DriverEntity> findByPhoneNumberOrderByCreatedAtAsc(String phoneNumber);

    List<DriverEntity> findByPhoneNumberInOrderByCreatedAtAsc(Collection<String> phoneNumbers);

    boolean existsByPhoneNumberAndTenantId(String phoneNumber, String tenantId);

    boolean existsByPhoneNumberAndTenantIdIsNull(String phoneNumber);

    // Native so legacy status values outside DriverStatus (e.g. the column default 'INACTIVE')
    // don't break enum mapping — they still count toward the total.
    @Query(value = "SELECT status, COUNT(*) FROM drivers GROUP BY status", nativeQuery = true)
    List<Object[]> countGroupByStatus();

    /** As {@link #countGroupByStatus()}, limited to one organization plus drivers with none. */
    @Query(value = "SELECT status, COUNT(*) FROM drivers WHERE tenant_id = :tenantId OR tenant_id IS NULL GROUP BY status",
            nativeQuery = true)
    List<Object[]> countGroupByStatusForTenant(@Param("tenantId") String tenantId);

    /** As {@link #countGroupByStatus()}, limited to drivers with no organization. */
    @Query(value = "SELECT status, COUNT(*) FROM drivers WHERE tenant_id IS NULL GROUP BY status", nativeQuery = true)
    List<Object[]> countGroupByStatusUnowned();

    long countByIsDriverOnlineTrue();

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE DriverEntity d SET d.status = :next, d.isDriverOnline = :online, d.updatedAt = :now "
            + "WHERE d.id = :id AND d.status = :expected")
    int transitionStatus(@Param("id") String id, @Param("expected") DriverStatus expected,
                         @Param("next") DriverStatus next, @Param("online") boolean online,
                         @Param("now") LocalDateTime now);

    long countByCreatedAtBetween(LocalDateTime from, LocalDateTime to);

    long countByCreatedAtGreaterThanEqual(LocalDateTime from);

    long countByCreatedAtLessThanEqual(LocalDateTime to);
}
