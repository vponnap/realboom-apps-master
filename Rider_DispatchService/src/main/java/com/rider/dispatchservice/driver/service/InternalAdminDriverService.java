package com.rider.dispatchservice.driver.service;

import com.rider.dispatchservice.driver.DriverConstants;
import com.rider.dispatchservice.driver.dto.DriverEventSummaryResponse;
import com.rider.dispatchservice.driver.dto.DriverPageResponse;
import com.rider.dispatchservice.driver.dto.DriverResponse;
import com.rider.dispatchservice.driver.dto.DriverStatsResponse;
import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.RideRequestEventType;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.driver.repository.DriverRideRequestEventRepository;
import com.rider.dispatchservice.shared.exception.BookingException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Read-side lookups for Rider_AdminAPI's internal endpoints (bulk driver lookup, event
 * summaries). Reads go straight to Postgres, not the Redis profile cache, so the admin panel
 * always sees committed data.
 */
@Service
@RequiredArgsConstructor
public class InternalAdminDriverService {

    public static final int MAX_BULK_VALUES = DriverConstants.MAX_BULK_VALUES;
    public static final int MAX_PAGE_SIZE = DriverConstants.MAX_PAGE_SIZE;

    private final DriverRepository driverRepository;
    private final DriverRideRequestEventRepository eventRepository;

    /**
     * Counts for the admin dashboards: total, per status, online now, and created inside {@code [from, to]}
     * (open-ended when a bound is null).
     */
    @Transactional(readOnly = true)
    public DriverStatsResponse stats(Instant createdFrom, Instant createdTo) {
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (Object[] row : driverRepository.countGroupByStatus()) {
            byStatus.put(String.valueOf(row[0]), ((Number) row[1]).longValue());
        }
        ZoneId zone = ZoneId.systemDefault();
        LocalDateTime from = createdFrom == null ? null : LocalDateTime.ofInstant(createdFrom, zone);
        LocalDateTime to = createdTo == null ? null : LocalDateTime.ofInstant(createdTo, zone);
        return new DriverStatsResponse(driverRepository.count(), byStatus, driverRepository.countByIsDriverOnlineTrue(),
                driverRepository.countByCreatedAtWithin(from, to));
    }

    /** One page of every driver (newest first) for the admin "All drivers" list; size is capped at {@link #MAX_PAGE_SIZE}. */
    @Transactional(readOnly = true)
    public DriverPageResponse page(String search, int page, int size) {
        var result = driverRepository.search(search,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE), Sort.by(Sort.Direction.DESC, "createdAt")));
        return new DriverPageResponse(result.getContent().stream().map(DriverResponse::from).toList(),
                result.getTotalElements());
    }

    /**
     * Every driver whose id is in {@code ids} or whose phone matches (any
     * {@link PhoneNumberVariants} spelling of) an entry in {@code phones}. De-duplicated by id;
     * id matches first (in request order), then phone matches (in request order).
     */
    @Transactional(readOnly = true)
    public List<DriverResponse> bulkLookup(List<String> phones, List<String> ids) {
        List<String> cleanPhones = clean(phones);
        List<String> cleanIds = clean(ids);
        if (cleanPhones.size() + cleanIds.size() > MAX_BULK_VALUES) {
            throw new BookingException("At most " + MAX_BULK_VALUES + " phones+ids values are allowed per request");
        }
        Map<String, DriverEntity> result = new LinkedHashMap<>();
        if (!cleanIds.isEmpty()) {
            Map<String, DriverEntity> byId = new LinkedHashMap<>();
            driverRepository.findAllById(cleanIds).forEach(d -> byId.put(d.getId(), d));
            cleanIds.stream().map(byId::get).filter(Objects::nonNull).forEach(d -> result.putIfAbsent(d.getId(), d));
        }
        if (!cleanPhones.isEmpty()) {
            Set<String> variants = new LinkedHashSet<>();
            cleanPhones.forEach(p -> variants.addAll(PhoneNumberVariants.of(p)));
            Map<String, DriverEntity> byStoredPhone = new LinkedHashMap<>();
            driverRepository.findByPhoneNumberIn(variants).forEach(d -> byStoredPhone.put(d.getPhoneNumber(), d));
            for (String phone : cleanPhones) {
                for (String variant : PhoneNumberVariants.of(phone)) {
                    DriverEntity d = byStoredPhone.get(variant);
                    if (d != null) {
                        result.putIfAbsent(d.getId(), d);
                    }
                }
            }
        }
        return result.values().stream().map(DriverResponse::from).toList();
    }

    /**
     * OFFERED/ACCEPTED/DECLINED/EXPIRED counts per requested driver id, aggregated in SQL
     * (GROUP BY driver_id, event_type). Every requested id gets a row (zeros if no events),
     * in request order, de-duplicated.
     */
    @Transactional(readOnly = true)
    public List<DriverEventSummaryResponse> eventSummary(List<String> driverIds) {
        List<String> ids = clean(driverIds);
        if (ids.size() > MAX_BULK_VALUES) {
            throw new BookingException("At most " + MAX_BULK_VALUES + " driverIds are allowed per request");
        }
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<String, Map<RideRequestEventType, Long>> counts = new LinkedHashMap<>();
        for (Object[] row : eventRepository.countByDriverIdInGroupByDriverIdAndEventType(ids)) {
            if (row[1] == null) {
                continue;
            }
            counts.computeIfAbsent((String) row[0], k -> new EnumMap<>(RideRequestEventType.class))
                    .put((RideRequestEventType) row[1], ((Number) row[2]).longValue());
        }
        List<DriverEventSummaryResponse> out = new ArrayList<>(ids.size());
        for (String id : ids) {
            Map<RideRequestEventType, Long> c = counts.getOrDefault(id, Map.of());
            out.add(DriverEventSummaryResponse.builder()
                    .driverId(id)
                    .offered(c.getOrDefault(RideRequestEventType.OFFERED, 0L))
                    .accepted(c.getOrDefault(RideRequestEventType.ACCEPTED, 0L))
                    .declined(c.getOrDefault(RideRequestEventType.DECLINED, 0L))
                    .expired(c.getOrDefault(RideRequestEventType.EXPIRED, 0L))
                    .build());
        }
        return out;
    }

    /** Trims, drops blanks, de-duplicates (keeping first occurrence order). */
    private static List<String> clean(List<String> values) {
        if (values == null) {
            return List.of();
        }
        Set<String> out = new LinkedHashSet<>();
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                out.add(v.trim());
            }
        }
        return new ArrayList<>(out);
    }
}
