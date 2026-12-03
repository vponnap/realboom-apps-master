package com.rider.customerservice.customer.repository;

import com.rider.customerservice.customer.entity.AccountStatus;
import com.rider.customerservice.customer.entity.CustomerEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Database-agnostic persistence port for customers. Implementations (e.g.
 * {@code jpa.CustomerRepositoryImpl}) own the storage-specific details, so callers can swap
 * the backing store without touching the service layer.
 */
public interface CustomerRepository {

    CustomerEntity save(CustomerEntity customer);

    Optional<CustomerEntity> findById(String customerId);

    boolean existsById(String customerId);

    void delete(CustomerEntity customer);

    /** Oldest first, at most {@code limit}: customers of every organization whose welcome credits are still to grant. */
    List<CustomerEntity> findAwaitingWelcomeCredits(int limit);

    /** Records the grant on this one column, so a profile edit running at the same moment is not overwritten. */
    void markWelcomeCreditsGranted(String customerId, LocalDateTime grantedAt);

    /**
     * True when {@code phoneNumber} is already held by a customer of the given organization (null = the unowned
     * rows). Phone numbers are unique per organization, so another organization's row never counts.
     */
    boolean existsByPhoneNumberInOrganization(String phoneNumber, String tenantId);

    // ── Admin (internal) queries — all evaluated in the database ────────────────

    /**
     * Case-insensitive "contains" match of {@code search} against name, phoneNumber and email
     * (null/blank = no text filter), optionally restricted to {@code status} (null = any).
     * A {@code status} of ACTIVE also matches rows whose status column is NULL (legacy rows).
     */
    Page<CustomerEntity> searchForAdmin(String search, AccountStatus status, Pageable pageable);

    long count();

    /** Count by status; ACTIVE also counts NULL-status rows (see {@link #searchForAdmin}). */
    long countByStatus(AccountStatus status);

    /** Customers with createdAt strictly before {@code before} (NULL createdAt excluded). */
    long countCreatedBefore(LocalDateTime before);

    /** New-customer counts per calendar month for createdAt >= {@code from}; months with no rows are absent. */
    Map<YearMonth, Long> countCreatedPerMonthSince(LocalDateTime from);
}
