package com.rider.customerservice.admin.service;

import com.rider.customerservice.admin.AdminCustomerConstants;
import com.rider.customerservice.admin.dto.AdminCustomerPage;
import com.rider.customerservice.admin.dto.AdminCustomerResponse;
import com.rider.customerservice.admin.dto.AdminCustomerStatsResponse;
import com.rider.customerservice.admin.dto.ModerationResult;
import com.rider.customerservice.admin.dto.ReactivateCustomerRequest;
import com.rider.customerservice.admin.dto.SuspendCustomerRequest;
import com.rider.customerservice.customer.entity.AccountStatus;
import com.rider.customerservice.customer.entity.CustomerEntity;
import com.rider.customerservice.customer.repository.CustomerRepository;
import com.rider.customerservice.rating.dto.DriverRatingSummaryResponse;
import com.rider.customerservice.rating.repository.DriverRatingFeedbackRepository;
import com.rider.customerservice.rating.repository.DriverRatingFeedbackRepository.DriverRatingAggregate;
import com.rider.customerservice.shared.exception.CustomerServiceException;
import com.rider.customerservice.shared.exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Backs the service-authenticated /api/v1/internal/admin/** endpoints consumed by Rider_AdminAPI
 * (replacing its legacy Mongo {@code users}/{@code user_feedbacks} reads). All filtering, paging
 * and aggregation is done in the database.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AdminCustomerService {

    public static final int MAX_PAGE_SIZE = AdminCustomerConstants.MAX_PAGE_SIZE;
    public static final int MAX_STATS_MONTHS = AdminCustomerConstants.MAX_STATS_MONTHS;
    public static final int MAX_DRIVER_IDS = AdminCustomerConstants.MAX_DRIVER_IDS;

    private final CustomerRepository customerRepository;
    private final DriverRatingFeedbackRepository ratingRepository;

    /** Zone the zone-less customers TIMESTAMP columns are written in (LocalDateTime.now()). */
    private final ZoneId zone = ZoneId.systemDefault();
    private Clock clock = Clock.system(ZoneId.systemDefault());

    /** Test hook for "now" (stats month window, suspend-until validation). */
    public void setClock(Clock clock) {
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AdminCustomerPage listCustomers(String search, String status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(MAX_PAGE_SIZE, Math.max(1, size));
        AccountStatus statusFilter = parseStatus(status);
        PageRequest pageable = PageRequest.of(safePage, safeSize,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id")));
        String safeSearch = StringUtils.hasText(search)
                ? search.trim().substring(0, Math.min(search.trim().length(), AdminCustomerConstants.MAX_SEARCH_LENGTH))
                : null;
        Page<CustomerEntity> result = customerRepository.searchForAdmin(safeSearch, statusFilter, pageable);
        List<AdminCustomerResponse> content = result.getContent().stream()
                .map(c -> AdminCustomerResponse.from(c, zone))
                .toList();
        return new AdminCustomerPage(content, result.getTotalElements(), result.getTotalPages(), safePage, safeSize);
    }

    @Transactional(readOnly = true)
    public AdminCustomerResponse getCustomer(String customerId) {
        return AdminCustomerResponse.from(findOrThrow(customerId), zone);
    }

    @Transactional
    public AdminCustomerResponse suspend(String customerId, SuspendCustomerRequest request) {
        return suspendWithSnapshot(customerId, request).after();
    }

    /** Suspends the customer and returns the before/after views, all inside one transaction. */
    @Transactional
    public ModerationResult suspendWithSnapshot(String customerId, SuspendCustomerRequest request) {
        CustomerEntity customer = findOrThrow(customerId);
        AdminCustomerResponse before = AdminCustomerResponse.from(customer, zone);
        Instant until = request == null ? null : request.until();
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime untilLocal = until == null ? null : LocalDateTime.ofInstant(until, zone);
        if (untilLocal != null && !untilLocal.isAfter(now)) {
            throw new CustomerServiceException("until must be in the future");
        }
        customer.setStatus(AccountStatus.SUSPENDED);
        customer.setSuspendedUntil(untilLocal);
        customer.setSuspensionReason(request == null ? null : trimToNull(request.reason()));
        customer.setSuspendedBy(request == null ? null : trimToNull(request.adminUserId()));
        customer.setUpdatedAt(now);
        CustomerEntity saved = customerRepository.save(customer);
        log.info("Customer {} suspended by admin {} until {}", customerId, saved.getSuspendedBy(), until);
        return new ModerationResult(before, AdminCustomerResponse.from(saved, zone), saved.getTenantId());
    }

    @Transactional
    public AdminCustomerResponse reactivate(String customerId, ReactivateCustomerRequest request) {
        return reactivateWithSnapshot(customerId, request).after();
    }

    /** Reactivates the customer and returns the before/after views, all inside one transaction. */
    @Transactional
    public ModerationResult reactivateWithSnapshot(String customerId, ReactivateCustomerRequest request) {
        CustomerEntity customer = findOrThrow(customerId);
        AdminCustomerResponse before = AdminCustomerResponse.from(customer, zone);
        customer.setStatus(AccountStatus.ACTIVE);
        customer.setSuspendedUntil(null);
        customer.setSuspensionReason(null);
        customer.setSuspendedBy(null);
        customer.setUpdatedAt(LocalDateTime.now(clock));
        CustomerEntity saved = customerRepository.save(customer);
        log.info("Customer {} reactivated by admin {}", customerId,
                request == null ? null : trimToNull(request.adminUserId()));
        return new ModerationResult(before, AdminCustomerResponse.from(saved, zone), saved.getTenantId());
    }

    @Transactional(readOnly = true)
    public AdminCustomerStatsResponse stats(int months) {
        int safeMonths = Math.min(MAX_STATS_MONTHS, Math.max(1, months));
        YearMonth current = YearMonth.now(clock);
        YearMonth first = current.minusMonths(safeMonths - 1L);
        LocalDateTime windowStart = first.atDay(1).atStartOfDay();

        long cumulative = customerRepository.countCreatedBefore(windowStart);
        Map<YearMonth, Long> perMonth = customerRepository.countCreatedPerMonthSince(windowStart);
        List<AdminCustomerStatsResponse.MonthlyCount> monthly = new ArrayList<>(safeMonths);
        for (YearMonth m = first; !m.isAfter(current); m = m.plusMonths(1)) {
            long created = perMonth.getOrDefault(m, 0L);
            cumulative += created;
            monthly.add(new AdminCustomerStatsResponse.MonthlyCount(m.toString(), created, cumulative));
        }
        return new AdminCustomerStatsResponse(
                customerRepository.count(),
                customerRepository.countByStatus(AccountStatus.ACTIVE),
                customerRepository.countByStatus(AccountStatus.SUSPENDED),
                customerRepository.countByStatus(AccountStatus.BANNED),
                monthly);
    }

    @Transactional(readOnly = true)
    public List<DriverRatingSummaryResponse> driverRatingSummaries(String driverIdsCsv) {
        Set<String> ids = driverIdsCsv == null ? Set.of() : Arrays.stream(driverIdsCsv.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (ids.size() > MAX_DRIVER_IDS) {
            throw new CustomerServiceException("At most " + MAX_DRIVER_IDS + " driverIds are allowed per request");
        }
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<String, DriverRatingAggregate> byDriver = ratingRepository.aggregateByDriverIds(ids).stream()
                .collect(Collectors.toMap(DriverRatingAggregate::driverId, Function.identity()));
        return ids.stream().map(id -> {
            DriverRatingAggregate agg = byDriver.get(id);
            if (agg == null) {
                return new DriverRatingSummaryResponse(id, 0.0, 0L);
            }
            double avg = agg.averageRating() == null ? 0.0 : agg.averageRating();
            return new DriverRatingSummaryResponse(id, avg, agg.ratingCount());
        }).toList();
    }

    private CustomerEntity findOrThrow(String customerId) {
        return customerRepository.findById(customerId)
                .orElseThrow(() -> new NotFoundException("Customer not found: " + customerId));
    }

    /** Blank or "ALL" means no filter; otherwise an AccountStatus name (case-insensitive). */
    static AccountStatus parseStatus(String status) {
        if (!StringUtils.hasText(status) || AdminCustomerConstants.STATUS_FILTER_ALL.equalsIgnoreCase(status.trim())) {
            return null;
        }
        try {
            return AccountStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new CustomerServiceException("Unknown status: " + status
                    + ". Allowed: " + Arrays.toString(AccountStatus.values()));
        }
    }

    private static String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
