package com.rider.dispatchservice.driver.repository;

import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverStatus;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Persistence port for the {@code drivers} table. Database-agnostic by design:
 * implementations (e.g. {@code jpa.DriverRepositoryImpl}) own the storage-specific
 * details, so callers can swap the backing store without touching the service layer.
 */
public interface DriverRepository {

    DriverEntity save(DriverEntity driver);

    Optional<DriverEntity> findById(String driverId);

    boolean existsById(String driverId);

    /**
     * The driver with this exact phone number that the caller should see: its own organization's first, else the
     * unowned one, never another organization's; for an unrestricted caller the unowned one, else the oldest. Never
     * throws on several matches (the same number may exist in several organizations).
     */
    Optional<DriverEntity> findByPhoneNumber(String phoneNumber);

    /** As {@link #findByPhoneNumber}, for several numbers: at most one driver per stored phone number. */
    List<DriverEntity> findByPhoneNumberIn(Collection<String> phoneNumbers);

    /** True when the number is already held by a driver of the given organization (null = the unowned drivers). */
    boolean existsByPhoneNumberInOrganization(String phoneNumber, String tenantId);

    List<DriverEntity> findAllById(Collection<String> driverIds);

    /**
     * Atomic compare-and-set of a driver's status, also keeping {@code is_driver_online} in step
     * (false for OFFLINE/SUSPENDED, true otherwise).
     *
     * @return 1 if the driver was in {@code expected} and is now in {@code next}, 0 otherwise
     */
    int transitionStatus(String driverId, DriverStatus expected, DriverStatus next, LocalDateTime now);

    long count();

    /**
     * One page of drivers whose name, phone, e-mail or vehicle number contains {@code search}
     * (case-insensitive); a null or blank search matches every driver.
     */
    Page<DriverEntity> search(String search, Pageable pageable);

    /** Rows of {@code [String status, Number count]} from GROUP BY status (raw column values). */
    List<Object[]> countGroupByStatus();

    long countByIsDriverOnlineTrue();

    /** created_at within the given bounds (inclusive); a null bound is open-ended. */
    long countByCreatedAtWithin(LocalDateTime from, LocalDateTime to);
}
