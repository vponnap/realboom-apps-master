package com.rider.admin.analytics.service;

import com.rider.admin.analytics.AnalyticsConstants;
import com.fasterxml.jackson.databind.JsonNode;
import com.rider.admin.driver.model.Driver;
import com.rider.admin.integration.customer.CustomerServiceClient;
import com.rider.admin.integration.dispatch.DispatchServiceClient;
import com.rider.admin.integration.ride.RideServiceClient;
import com.rider.admin.shared.enums.DriverStatus;
import com.rider.admin.shared.enums.VendorStatus;
import com.rider.admin.shared.enums.VehicleStatus;
import com.rider.admin.shared.money.Amounts;
import com.rider.admin.shared.persistence.DocQuery;
import com.rider.admin.shared.persistence.DocumentStore;
import com.rider.admin.vendor.model.Vendor;
import com.rider.admin.vehicle.model.Vehicle;
import com.rider.admin.shared.time.TolerantTimestamps;
import com.rider.admin.shared.time.JsonTimestamps;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Clock;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class AnalyticsService {


    // Admin-owned drivers/vendors/vehicles via the active backend (Mongo or Postgres, per
    // rider.admin.persistence.type) -- a MongoTemplate here would stop the postgres profile booting.
    private final DocumentStore store;
    private final RideServiceClient rideServiceClient;
    private final DispatchServiceClient dispatchServiceClient;
    private final CustomerServiceClient customerServiceClient;
    private final Clock legacyClock;

    public AnalyticsService(DocumentStore store,
                             RideServiceClient rideServiceClient,
                             DispatchServiceClient dispatchServiceClient,
                             CustomerServiceClient customerServiceClient,
                             Clock legacyClock) {
        this.legacyClock = legacyClock;
        this.store = store;
        this.rideServiceClient = rideServiceClient;
        this.dispatchServiceClient = dispatchServiceClient;
        this.customerServiceClient = customerServiceClient;
    }


    // ── Public API ───────────────────────────────────────────────────────────────

    public Map<String, Object> getSummary() {
        Map<String, Object> summary = new HashMap<>();
        JsonNode driverStats = dispatchDriverStats(null, null);
        summary.put("totalDrivers", driverStats != null ? driverStats.path("total").asLong(0)
                : store.count(Driver.class, DocQuery.all()));
        summary.put("activeDrivers", driverStats != null ? activeDriversOf(driverStats)
                : store.count(Driver.class, DocQuery.where("status", DriverStatus.ACTIVE)));
        summary.put("pendingDrivers", store.count(Driver.class, DocQuery.all().in("status", List.of(DriverStatus.DOCS_UPLOADED, DriverStatus.UNDER_REVIEW))));
        summary.put("totalVendors", store.count(Vendor.class, DocQuery.all()));
        summary.put("activeVendors", store.count(Vendor.class, DocQuery.where("status", VendorStatus.APPROVED)));
        summary.put("totalVehicles", store.count(Vehicle.class, DocQuery.all()));
        summary.put("activeVehicles", store.count(Vehicle.class, DocQuery.where("status", VehicleStatus.ACTIVE)));
        // Counted by RideService in one query instead of paging through every ride.
        RideStatusTally rides = RideStatusTally.of(rideServiceClient.statusCounts(null, null));
        summary.put("totalRides", Math.toIntExact(rides.total()));
        summary.put("completedRides", rides.completed());
        return summary;
    }

    public Map<String, Object> getDashboardSummary() {
        ZoneId zone = legacyClock.getZone();
        Instant startOfDay = LocalDateTime.of(LocalDateTime.now(zone).toLocalDate(), LocalTime.MIN).atZone(zone).toInstant();
        Instant endOfDay = LocalDateTime.of(LocalDateTime.now(zone).toLocalDate(), LocalTime.MAX).atZone(zone).toInstant();

        // Only today's rides are read; the all-time figures (live rides, status breakdown) are counted by RideService.
        RideStatusTally allRides = RideStatusTally.of(rideServiceClient.statusCounts(null, null));
        List<Document> todayRides = mergedBookingRides(startOfDay, endOfDay).stream()
                .filter(ride -> isBetween(rideInstant(ride), startOfDay, endOfDay))
                .toList();

        JsonNode driverStats = dispatchDriverStats(startOfDay, endOfDay);
        long activeDrivers = driverStats != null ? driverStats.path("online").asLong(0)
                : store.count(Driver.class, DocQuery.where("status", DriverStatus.ACTIVE));
        long liveRides = allRides.inProgress();
        long pendingDrivers = store.count(Driver.class, DocQuery.all().in("status", List.of(DriverStatus.DOCS_UPLOADED, DriverStatus.UNDER_REVIEW)));
        long documentsResubmitted = store.count(Driver.class, DocQuery.where("status", DriverStatus.DOCS_REJECTED));
        long pendingVendors = store.count(Vendor.class, DocQuery.where("status", VendorStatus.PENDING_REVIEW));
        long newDriverSignups = driverStats != null ? driverStats.path("createdBetween").asLong(0)
                : store.count(Driver.class, DocQuery.all().gte("createdAt", startOfDay).lte("createdAt", endOfDay));

        BigDecimal revenue = Amounts.sum(todayRides.stream()
                .filter(ride -> !status(ride).contains("CANCELLED"))
                .map(this::rideFare));
        long cancellations = todayRides.stream().filter(ride -> status(ride).contains("CANCELLED")).count();
        BigDecimal avgFare = todayRides.isEmpty() ? BigDecimal.ZERO
                : Amounts.average(revenue, Math.max(todayRides.stream().filter(ride -> !status(ride).contains("CANCELLED")).count(), 1));

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("live", Map.of("active_drivers", activeDrivers, "live_rides", liveRides));
        summary.put("today", Map.of(
                "revenue", Amounts.wholeMoney(revenue),
                "total_rides", todayRides.size(),
                "avg_fare", Amounts.wholeMoney(avgFare),
                "cancellations", cancellations,
                "new_users", 0,
                "new_driver_signups", newDriverSignups
        ));
        summary.put("pending_approvals", Map.of(
                "drivers", pendingDrivers,
                "vendors", pendingVendors,
                "documents_resubmitted", documentsResubmitted
        ));
        summary.put("alerts", dashboardAlerts(activeDrivers, liveRides));
        summary.put("ride_hour_data", hourlyRideData(todayRides));
        summary.put("status_breakdown", statusBreakdown(allRides));
        return summary;
    }

    public Map<String, Object> getRideAnalytics(Instant from, Instant to) {
        List<Document> rides = getRidesInRange(from, to);
        long total = rides.size();
        long completed = rides.stream().filter(r -> "COMPLETED".equals(status(r))).count();

        BigDecimal totalFare = Amounts.sum(rides.stream()
                .filter(r -> "COMPLETED".equals(status(r)))
                .map(this::rideFare));
        BigDecimal avgFare = Amounts.average(totalFare, completed);

        long cancelledByUser = rides.stream()
                .filter(r -> status(r).contains("CANCELLED") && "CUSTOMER".equalsIgnoreCase(string(r, "cancelledBy")))
                .count();
        long cancelledByDriver = rides.stream()
                .filter(r -> status(r).contains("CANCELLED") && "DRIVER".equalsIgnoreCase(string(r, "cancelledBy")))
                .count();

        double cancelUserPct = total > 0 ? Math.round((cancelledByUser * 100.0 / total) * 10.0) / 10.0 : 0;
        double cancelDriverPct = total > 0 ? Math.round((cancelledByDriver * 100.0 / total) * 10.0) / 10.0 : 0;

        Map<String, Long> dailyCount = rides.stream()
                .filter(r -> rideInstant(r) != null)
                .collect(Collectors.groupingBy(
                        r -> rideInstant(r).atZone(legacyClock.getZone()).toLocalDate().toString(),
                        Collectors.counting()
                ));
        List<Map<String, Object>> dailyRides = dailyCount.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("date", e.getKey());
                    row.put("ride_count", e.getValue());
                    return row;
                })
                .collect(Collectors.toList());

        Map<String, Long> peakCount = rides.stream()
                .filter(r -> rideInstant(r) != null)
                .collect(Collectors.groupingBy(r -> {
                    var dt = rideInstant(r).atZone(legacyClock.getZone());
                    return (dt.getDayOfWeek().getValue() - 1) + "_" + dt.getHour();
                }, Collectors.counting()));
        List<Map<String, Object>> peakHours = peakCount.entrySet().stream()
                .map(e -> {
                    String[] parts = e.getKey().split("_");
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("day", Integer.parseInt(parts[0]));
                    row.put("hour", Integer.parseInt(parts[1]));
                    row.put("ride_count", e.getValue());
                    return row;
                })
                .collect(Collectors.toList());

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total_rides", total);
        stats.put("completed", completed);
        stats.put("avg_fare", Amounts.wholeMoney(avgFare));
        stats.put("cancelled_user_pct", cancelUserPct);
        stats.put("cancelled_driver_pct", cancelDriverPct);
        stats.put("daily_rides", dailyRides);
        stats.put("peak_hours", peakHours);
        return stats;
    }

    public Map<String, Object> getRevenueAnalytics(Instant from, Instant to) {
        List<Document> rides = getRidesInRange(from, to);

        BigDecimal grossRevenue = Amounts.sum(rides.stream()
                .filter(r -> !status(r).contains("CANCELLED"))
                .map(this::rideFare));
        BigDecimal platformCommission = Amounts.money(grossRevenue.multiply(AnalyticsConstants.COMMISSION_RATE));
        BigDecimal netRevenue = grossRevenue.subtract(platformCommission);
        BigDecimal gstCollected = Amounts.money(platformCommission.multiply(AnalyticsConstants.GST_RATE));

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("gross_revenue", Amounts.wholeMoney(grossRevenue));
        summary.put("net_revenue", Amounts.wholeMoney(netRevenue));
        summary.put("platform_commission", Amounts.wholeMoney(platformCommission));
        summary.put("gst_collected", Amounts.wholeMoney(gstCollected));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("summary", summary);
        result.put("trend", buildRevenueTrend(rides, from, to));
        return result;
    }

    /** Dispatch's driver counts, or null when Dispatch cannot be reached (callers then use the admin registry). */
    private JsonNode dispatchDriverStats(Instant from, Instant to) {
        try {
            return dispatchServiceClient.stats(from, to);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Drivers that are not suspended: everyone Dispatch knows minus the SUSPENDED ones. */
    private long activeDriversOf(JsonNode stats) {
        return Math.max(0, stats.path("total").asLong(0) - stats.path("byStatus").path("SUSPENDED").asLong(0));
    }

    /**
     * Driver leaderboard. Rows come from Rider_DispatchService (every driver that has signed in, newest first, up to
     * {@value AnalyticsConstants#LEADERBOARD_SOURCE_SIZE}), enriched with the admin registry (name, vendor city), real acceptance rates
     * and ratings; registry drivers Dispatch does not know are appended with zero activity. Top 20 by accepted rides.
     */
    public Map<String, Object> getDriverAnalytics() {
        List<Driver> registry = store.find(Driver.class, DocQuery.all());
        Map<String, Driver> registryByPhone = new HashMap<>();
        registry.stream().filter(d -> d.getPhoneNumber() != null).forEach(d -> registryByPhone.put(d.getPhoneNumber(), d));

        List<JsonNode> dispatchDrivers = new ArrayList<>();
        try {
            JsonNode page = dispatchServiceClient.driversPage(null, 0, AnalyticsConstants.LEADERBOARD_SOURCE_SIZE);
            if (page != null) page.path("content").forEach(dispatchDrivers::add);
        } catch (RuntimeException e) {
            // Dispatch unreachable: the leaderboard falls back to the registry rows below.
        }

        List<String> dispatchIds = dispatchDrivers.stream().map(n -> text(n, "id")).filter(Objects::nonNull).distinct().toList();
        Map<String, JsonNode> eventSummary = dispatchIds.isEmpty() ? Map.of() : dispatchServiceClient.eventSummary(dispatchIds);
        Map<String, JsonNode> ratings = dispatchIds.isEmpty() ? Map.of() : customerServiceClient.driverRatings(dispatchIds);

        Set<String> vendorIds = registry.stream().filter(Driver::isVendorDriver).map(Driver::getVendorId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<String, String> vendorCityMap = new HashMap<>();
        if (!vendorIds.isEmpty()) {
            store.find(Vendor.class, DocQuery.all().in("id", vendorIds))
                    .forEach(v -> vendorCityMap.put(v.getId(), v.getCity() != null ? v.getCity() : ""));
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        Set<String> seenPhones = new HashSet<>();
        for (JsonNode dispatch : dispatchDrivers) {
            String phone = text(dispatch, "phoneNumber");
            if (phone != null) seenPhones.add(phone);
            Driver known = phone == null ? null : registryByPhone.get(phone);
            String name = known != null && known.getFullName() != null ? known.getFullName()
                    : (text(dispatch, "name") != null ? text(dispatch, "name") : phone);
            String city = known != null && known.isVendorDriver() && known.getVendorId() != null
                    ? vendorCityMap.getOrDefault(known.getVendorId(), "")
                    : (text(dispatch, "city") != null ? text(dispatch, "city") : "");
            String dispatchId = text(dispatch, "id");
            rows.add(leaderboardRow(name, city, eventSummary.get(dispatchId), ratings.get(dispatchId)));
        }
        for (Driver driver : registry) {
            if (driver.getPhoneNumber() != null && seenPhones.contains(driver.getPhoneNumber())) continue;
            String city = driver.isVendorDriver() && driver.getVendorId() != null
                    ? vendorCityMap.getOrDefault(driver.getVendorId(), "") : "";
            rows.add(leaderboardRow(driver.getFullName() != null ? driver.getFullName() : driver.getPhoneNumber(), city, null, null));
        }
        List<Map<String, Object>> data = rows.stream()
                .sorted((a, b) -> Long.compare((long) b.get("total_rides"), (long) a.get("total_rides")))
                .limit(20)
                .collect(Collectors.toList());

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("data", data);
        // One grouped count instead of one count per status.
        Map<String, Long> byStatus = groupCounts(Driver.class, "status", DocQuery.all());
        for (DriverStatus ds : DriverStatus.values()) {
            stats.put(ds.name(), byStatus.getOrDefault(ds.name(), 0L));
        }
        return stats;
    }

    private Map<String, Object> leaderboardRow(String name, String city, JsonNode events, JsonNode ratingData) {
        long accepted = events != null ? events.path("accepted").asLong(0) : 0L;
        long declined = events != null ? events.path("declined").asLong(0) : 0L;
        long requested = accepted + declined;
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("name", name);
        row.put("city", city);
        row.put("total_rides", accepted);
        row.put("total_requests", requested);
        row.put("avg_rating", ratingData != null ? ratingData.path("averageRating").asDouble(0) : 0.0);
        row.put("feedback_count", ratingData != null ? ratingData.path("ratingCount").asInt(0) : 0);
        row.put("acceptance_rate", requested > 0 ? Math.round((double) accepted / requested * 100.0) / 100.0 : 0.0);
        return row;
    }

    public Map<String, Object> getVendorAnalytics() {
        List<Vendor> vendors = store.find(Vendor.class, DocQuery.where("status", VendorStatus.APPROVED),
                Sort.by(Sort.Direction.DESC, "totalVehicles"), -1, 0);

        // Active vehicles of all listed vendors in one grouped count instead of one count per vendor.
        List<String> vendorIds = vendors.stream().map(Vendor::getId).filter(Objects::nonNull).toList();
        Map<String, Long> activeByVendor = vendorIds.isEmpty() ? Map.of() : groupCounts(Vehicle.class, "vendorId",
                DocQuery.where("status", VehicleStatus.ACTIVE).in("vendorId", vendorIds));
        List<Map<String, Object>> data = vendors.stream().map(vendor -> {
            long activeVehicles = vendor.getId() == null ? 0L : activeByVendor.getOrDefault(vendor.getId(), 0L);
            int totalVehicles = Math.max(vendor.getTotalVehicles(), (int) activeVehicles);
            double utilisation = totalVehicles > 0 ? (activeVehicles * 100.0 / totalVehicles) : 0;

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("company_name", vendor.getBusinessName() != null ? vendor.getBusinessName() : vendor.getOwnerName());
            row.put("total_vehicles", totalVehicles);
            row.put("active_vehicles", (int) activeVehicles);
            row.put("fleet_utilisation_pct", Math.round(utilisation * 10.0) / 10.0);
            return row;
        }).collect(Collectors.toList());

        return Map.of("data", data);
    }

    /** Proxy metrics derived from ride activity (no dedicated customer-activity log exists yet):
     *  DAU/MAU = distinct riders with a ride today / in the last 30 days, retention = share of MAU
     *  riders active on more than one day or first seen before the window, avg_ltv = mean total fare
     *  per rider within the window. */
    public Map<String, Object> getCustomerAnalytics() {
        List<Document> rides = mergedBookingRides();
        ZoneId zone = legacyClock.getZone();
        Instant now = Instant.now();
        Instant startOfDay = LocalDate.now(zone).atStartOfDay(zone).toInstant();
        Instant endOfDay = LocalDate.now(zone).atTime(LocalTime.MAX).atZone(zone).toInstant();
        Instant windowStart = now.minus(30, ChronoUnit.DAYS);

        Map<String, Instant> firstRideByUser = new HashMap<>();
        for (Document ride : rides) {
            String userId = string(ride, "userId");
            Instant at = rideInstant(ride);
            if (userId == null || userId.isBlank() || at == null) continue;
            firstRideByUser.merge(userId, at, (a, b) -> a.isBefore(b) ? a : b);
        }

        Set<String> dauUsers = new HashSet<>();
        Set<String> mauUsers = new HashSet<>();
        Map<String, BigDecimal> fareByUserInWindow = new HashMap<>();
        Map<String, Set<LocalDate>> activeDaysByUser = new HashMap<>();
        for (Document ride : rides) {
            String userId = string(ride, "userId");
            Instant at = rideInstant(ride);
            if (userId == null || userId.isBlank() || at == null) continue;
            if (isBetween(at, startOfDay, endOfDay)) dauUsers.add(userId);
            if (isBetween(at, windowStart, now)) {
                mauUsers.add(userId);
                fareByUserInWindow.merge(userId, rideFare(ride), BigDecimal::add);
                activeDaysByUser.computeIfAbsent(userId, k -> new HashSet<>())
                        .add(LocalDateTime.ofInstant(at, zone).toLocalDate());
            }
        }
        long returning = mauUsers.stream()
                .filter(u -> activeDaysByUser.getOrDefault(u, Set.of()).size() > 1
                        || firstRideByUser.getOrDefault(u, windowStart).isBefore(windowStart))
                .count();
        double retentionRate = mauUsers.isEmpty() ? 0 : Math.round(returning * 1000.0 / mauUsers.size()) / 10.0;
        BigDecimal avgLtv = Amounts.average(Amounts.sum(fareByUserInWindow.values().stream()), fareByUserInWindow.size());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("dau", dauUsers.size());
        result.put("mau", mauUsers.size());
        result.put("retention_rate", retentionRate);
        result.put("avg_ltv", Amounts.money(avgLtv, null));
        result.put("trend", buildCustomerTrend(rides, firstRideByUser, windowStart, now, zone));
        return result;
    }
    private List<Map<String, Object>> buildCustomerTrend(List<Document> rides, Map<String, Instant> firstRideByUser,
                                                           Instant from, Instant to, ZoneId zone) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MMM d").withZone(zone);
        long bucketDays = Math.max(1, ChronoUnit.DAYS.between(from, to) / 6);
        List<Map<String, Object>> trend = new ArrayList<>();
        Instant cursor = from;
        while (cursor.isBefore(to)) {
            Instant bucketStart = cursor;
            Instant bucketEnd = cursor.plus(bucketDays, ChronoUnit.DAYS);
            if (bucketEnd.isAfter(to)) bucketEnd = to;
            Set<String> usersInBucket = new HashSet<>();
            for (Document ride : rides) {
                String userId = string(ride, "userId");
                Instant at = rideInstant(ride);
                if (userId != null && !userId.isBlank() && isBetween(at, bucketStart, bucketEnd)) {
                    usersInBucket.add(userId);
                }
            }
            long newUsers = usersInBucket.stream()
                    .filter(u -> !firstRideByUser.getOrDefault(u, Instant.EPOCH).isBefore(bucketStart))
                    .count();
            long returningUsers = usersInBucket.size() - newUsers;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("period", formatter.format(bucketStart));
            row.put("returning", returningUsers);
            row.put("new", newUsers);
            trend.add(row);
            cursor = bucketEnd;
        }
        return trend;
    }

    public Map<String, Object> getZoneAnalytics() {
        List<Document> rides = mergedBookingRides();

        Map<String, Long> zoneCounts = new LinkedHashMap<>();
        Map<String, List<double[]>> zoneCoordsList = new HashMap<>();

        for (Document ride : rides) {
            String zone = extractZone(ride);
            if (zone == null || zone.equals("Unknown") || zone.isBlank()) continue;
            zoneCounts.merge(zone, 1L, Long::sum);
            double[] coords = extractPickupCoords(ride);
            if (coords != null) {
                zoneCoordsList.computeIfAbsent(zone, k -> new ArrayList<>()).add(coords);
            }
        }

        Map<String, double[]> centroids = new HashMap<>();
        zoneCoordsList.forEach((zone, coordsList) -> {
            double avgLat = coordsList.stream().mapToDouble(c -> c[0]).average().orElse(0);
            double avgLng = coordsList.stream().mapToDouble(c -> c[1]).average().orElse(0);
            if (avgLat != 0 && avgLng != 0) centroids.put(zone, new double[]{avgLat, avgLng});
        });

        long maxCount = zoneCounts.values().stream().mapToLong(Long::longValue).max().orElse(1);

        List<Map<String, Object>> zoneData = zoneCounts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(12)
                .map(e -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("zone_name", e.getKey());
                    row.put("ride_count", e.getValue());
                    row.put("intensity", Math.round((double) e.getValue() / maxCount * 100.0) / 100.0);
                    double[] centroid = centroids.get(e.getKey());
                    if (centroid != null) {
                        row.put("lat", centroid[0]);
                        row.put("lng", centroid[1]);
                    }
                    return row;
                })
                .collect(Collectors.toList());

        return Map.of("data", zoneData);
    }

    public String exportCsv(String tab, Instant from, Instant to) {
        StringBuilder csv = new StringBuilder();
        switch (tab != null ? tab : "summary") {
            case "revenue" -> {
                Map<String, Object> data = getRevenueAnalytics(from, to);
                csv.append("Period,Gross Revenue (Rs),Net Revenue (Rs)\n");
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> trend = (List<Map<String, Object>>) data.get("trend");
                if (trend != null) trend.forEach(row -> csv
                        .append(csvEscape(row.get("period"))).append(",")
                        .append(Amounts.of(row.get("gross_revenue"))).append(",")
                        .append(Amounts.of(row.get("net_revenue"))).append("\n"));
            }
            case "rides" -> {
                Map<String, Object> data = getRideAnalytics(from, to);
                csv.append("Date,Ride Count\n");
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> daily = (List<Map<String, Object>>) data.get("daily_rides");
                if (daily != null) daily.forEach(row -> csv
                        .append(row.get("date")).append(",").append(row.get("ride_count")).append("\n"));
            }
            case "drivers" -> {
                Map<String, Object> data = getDriverAnalytics();
                csv.append("Name,City,Total Rides,Avg Rating,Acceptance Rate\n");
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> driverData = (List<Map<String, Object>>) data.get("data");
                if (driverData != null) driverData.forEach(row -> csv
                        .append(csvEscape(row.get("name"))).append(",")
                        .append(csvEscape(row.get("city"))).append(",")
                        .append(row.get("total_rides")).append(",")
                        .append(row.get("avg_rating")).append(",")
                        .append(row.get("acceptance_rate")).append("\n"));
            }
            case "vendors" -> {
                Map<String, Object> data = getVendorAnalytics();
                csv.append("Company Name,Total Vehicles,Active Vehicles,Fleet Utilisation %\n");
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> vendorData = (List<Map<String, Object>>) data.get("data");
                if (vendorData != null) vendorData.forEach(row -> csv
                        .append(csvEscape(row.get("company_name"))).append(",")
                        .append(row.get("total_vehicles")).append(",")
                        .append(row.get("active_vehicles")).append(",")
                        .append(row.get("fleet_utilisation_pct")).append("\n"));
            }
            case "zones" -> {
                Map<String, Object> data = getZoneAnalytics();
                csv.append("Zone Name,Ride Count,Intensity\n");
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> zoneData = (List<Map<String, Object>>) data.get("data");
                if (zoneData != null) zoneData.forEach(row -> csv
                        .append(csvEscape(row.get("zone_name"))).append(",")
                        .append(row.get("ride_count")).append(",")
                        .append(row.get("intensity")).append("\n"));
            }
            case "customers" -> {
                Map<String, Object> data = getCustomerAnalytics();
                csv.append("DAU,MAU,Retention Rate %,Avg LTV (Rs)\n");
                csv.append(data.get("dau")).append(",")
                        .append(data.get("mau")).append(",")
                        .append(data.get("retention_rate")).append(",")
                        .append(Amounts.of(data.get("avg_ltv"))).append("\n");
            }
            default -> {
                Map<String, Object> data = getSummary();
                csv.append("Metric,Value\n");
                data.forEach((k, v) -> csv.append(k).append(",").append(v).append("\n"));
            }
        }
        return csv.toString();
    }

    // ── Private helpers ──────────────────────────────────────────────────────────

    /** All rides, sourced from Rider_RideService (the authoritative owner -- see
     *  RideServiceClient.findAllRaw) rather than a direct cross-service database read. Each raw
     *  RideResponse JSON node is normalized into the Document shape/field-names this file's
     *  existing helpers (status()/rideFare()/rideInstant()/extractZone()/extractPickupCoords())
     *  already expect, so those helpers needed no changes. */
    private List<Document> mergedBookingRides() {
        return mergedBookingRides(null, null);
    }

    private List<Document> mergedBookingRides(Instant from, Instant to) {
        List<Document> rides = new ArrayList<>();
        for (JsonNode node : rideServiceClient.findAllRaw(from, to)) {
            rides.add(toDocument(node));
        }
        return rides;
    }

    private Document toDocument(JsonNode node) {
        Document doc = new Document();
        doc.put("_id", text(node, "id"));
        doc.put("userId", text(node, "customerId"));
        doc.put("driverId", text(node, "driverId"));
        doc.put("status", RideServiceClient.toUiStatus(text(node, "status")).toUpperCase());
        doc.put("cancelledBy", text(node, "cancelledBy"));
        doc.put("createdAt", parseDateField(node, "createdAt"));
        doc.put("totalAmount", Amounts.orZero(Amounts.of(node, "finalFare")));
        doc.put("fareAmount", Amounts.orZero(Amounts.of(node, "estimatedFare")));
        doc.put("pickupLocation", text(node, "pickupAddress"));
        doc.put("pickupLat", numberOrZero(node, "pickupLat"));
        doc.put("pickupLng", numberOrZero(node, "pickupLng"));
        return doc;
    }

    private String text(JsonNode node, String field) {
        return node.path(field).isMissingNode() || node.path(field).isNull() ? null : node.path(field).asText();
    }

    private double numberOrZero(JsonNode node, String field) {
        return node.path(field).isNumber() ? node.path(field).asDouble() : 0;
    }

    /**
     * RideService serialises LocalDateTime as an array ([2026,10,10,22,11,13,92248422]) unless it is configured for ISO
     * text; both shapes are read, anything else is null.
     */
    private Instant parseDateField(JsonNode node, String field) {
        return TolerantTimestamps.toInstant(JsonTimestamps.raw(node, field), legacyClock.getZone());
    }

    private Instant parseLocalDateTime(String value) {
        return TolerantTimestamps.toInstant(value, legacyClock.getZone());
    }

    private List<Document> getRidesInRange(Instant from, Instant to) {
        return mergedBookingRides(from, to);
    }

    private List<Map<String, Object>> buildRevenueTrend(List<Document> rides, Instant from, Instant to) {
        long daysBetween = (from != null && to != null) ? ChronoUnit.DAYS.between(from, to) : 30;
        ZoneId zone = legacyClock.getZone();
        DateTimeFormatter formatter = daysBetween <= 14
                ? DateTimeFormatter.ofPattern("MMM d").withZone(zone)
                : daysBetween <= 90
                ? DateTimeFormatter.ofPattern("'Wk' w, yyyy").withZone(zone)
                : DateTimeFormatter.ofPattern("MMM yyyy").withZone(zone);

        Map<String, BigDecimal[]> grouped = new LinkedHashMap<>();
        for (Document ride : rides) {
            if (status(ride).contains("CANCELLED")) continue;
            Instant instant = rideInstant(ride);
            if (instant == null) continue;
            String period = formatter.format(instant);
            BigDecimal[] totals = grouped.computeIfAbsent(period, k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            BigDecimal fare = rideFare(ride);
            totals[0] = totals[0].add(fare);
            totals[1] = totals[1].add(fare.multiply(AnalyticsConstants.NET_SHARE));
        }

        return grouped.entrySet().stream()
                .map(e -> {
                    Map<String, Object> point = new LinkedHashMap<>();
                    point.put("period", e.getKey());
                    point.put("gross_revenue", Amounts.wholeMoney(e.getValue()[0]));
                    point.put("net_revenue", Amounts.wholeMoney(e.getValue()[1]));
                    return point;
                })
                .collect(Collectors.toList());
    }

    private String extractZone(Document ride) {
        String addr = coalesce(
                string(ride, "pickupLocation"),
                string(ride, "pickupAddress"),
                string(ride, "origin"),
                string(ride, "pickup")
        );
        if (addr == null || addr.isBlank()) return "Unknown";
        String zone = addr.split(",")[0].trim();
        return zone.length() > 2 ? zone : "Unknown";
    }

    private List<Map<String, Object>> hourlyRideData(List<Document> rides) {
        Map<Integer, Long> byHour = rides.stream()
                .map(this::rideInstant).filter(Objects::nonNull)
                .collect(Collectors.groupingBy(
                        i -> i.atZone(legacyClock.getZone()).getHour(), Collectors.counting()));

        List<Map<String, Object>> data = new ArrayList<>();
        for (int hour = 0; hour < 24; hour += 2) {
            int w = hour, w2 = hour + 1;
            long count = byHour.entrySet().stream()
                    .filter(e -> e.getKey() == w || e.getKey() == w2)
                    .mapToLong(Map.Entry::getValue).sum();
            data.add(Map.of("name", hourLabel(hour), "rides", count));
        }
        return data;
    }

    private List<Map<String, Object>> statusBreakdown(RideStatusTally rides) {
        long otherCancelled = rides.cancelled() - rides.cancelledByCustomer() - rides.cancelledByDriver();
        return List.of(
                statusSegment("Completed", rides.completed(), "#10b981"),
                statusSegment("In Progress", rides.open(), "#3b82f6"),
                statusSegment("Cancelled by User", rides.cancelledByCustomer(), "#f59e0b"),
                statusSegment("Cancelled by Driver", rides.cancelledByDriver() + Math.max(otherCancelled, 0), "#ef4444")
        );
    }

    /** Group-by count of one field as a map (missing groups count as zero for the caller). */
    private Map<String, Long> groupCounts(Class<?> type, String field, DocQuery query) {
        Map<String, Long> counts = new HashMap<>();
        for (Map.Entry<String, Long> group : store.countBy(type, field, query, AnalyticsConstants.ALL_GROUPS)) {
            if (group.getKey() != null) counts.merge(group.getKey(), group.getValue(), Long::sum);
        }
        return counts;
    }

    private Map<String, Object> statusSegment(String name, long value, String color) {
        return Map.of("name", name, "value", value, "color", color);
    }

    private List<Map<String, Object>> dashboardAlerts(long activeDrivers, long liveRides) {
        List<Map<String, Object>> alerts = new ArrayList<>();
        // Surge-zone alerts dropped: surgeMultiplier isn't persisted on Rider_RideService's
        // RideResponse (it's a transient pricing-quote field, never stored on the ride record),
        // so this alert type can't be reproduced now that ride data comes from RideService
        // instead of the legacy Mongo collection.
        if (liveRides > 0 && activeDrivers > 0 && liveRides > activeDrivers) {
            long deficitPct = Math.round(((double) (liveRides - activeDrivers) / activeDrivers) * 100);
            alerts.add(Map.of("area", "Network", "type", "driver_deficit", "deficit_pct", deficitPct));
        }
        return alerts;
    }

    private Instant rideInstant(Document ride) {
        Object value = coalesceObject(ride.get("createdAt"), ride.get("requestedAt"), ride.get("timestamp"));
        return TolerantTimestamps.toInstant(value, legacyClock.getZone());
    }

    private boolean isBetween(Instant value, Instant from, Instant to) {
        if (value == null) return false;
        if (from != null && value.isBefore(from)) return false;
        if (to != null && value.isAfter(to)) return false;
        return true;
    }

    /** The ride's charged amount: its total, or its estimated fare while the total is not positive; zero when neither is set. */
    private BigDecimal rideFare(Document ride) {
        BigDecimal total = Amounts.orZero(Amounts.of(ride.get("totalAmount")));
        return total.signum() > 0 ? total : Amounts.orZero(Amounts.of(ride.get("fareAmount")));
    }

    private String status(Document ride) {
        String s = string(ride, "status");
        return s == null ? "" : s.toUpperCase();
    }

    private double number(Document document, String key) {
        Object value = document == null ? null : document.get(key);
        return value instanceof Number n ? n.doubleValue() : 0;
    }

    private String string(Document document, String key) {
        Object value = document == null ? null : document.get(key);
        return value == null ? null : String.valueOf(value);
    }


    private Object coalesceObject(Object... values) {
        for (Object v : values) if (v != null) return v;
        return null;
    }

    private String coalesce(String... values) {
        for (String v : values) if (v != null && !v.isBlank()) return v;
        return null;
    }

    private String hourLabel(int hour) {
        int n = hour % 24;
        if (n == 0) return "12am";
        if (n < 12) return n + "am";
        if (n == 12) return "12pm";
        return (n - 12) + "pm";
    }

    private double[] extractPickupCoords(Document ride) {
        double lat = firstNonZero(
                number(ride, "pickupLat"), number(ride, "pickupLatitude"),
                number(ride, "pickup_lat"), number(ride, "startLat"),
                number(ride, "startLatitude"), number(ride, "originLat")
        );
        double lng = firstNonZero(
                number(ride, "pickupLng"), number(ride, "pickupLongitude"),
                number(ride, "pickup_lng"), number(ride, "startLng"),
                number(ride, "startLongitude"), number(ride, "originLng")
        );
        if (lat != 0 && lng != 0) return new double[]{lat, lng};

        for (String field : new String[]{"pickup", "origin", "startLocation"}) {
            Object obj = ride.get(field);
            if (obj instanceof Document d) {
                double nestedLat = firstNonZero(number(d, "lat"), number(d, "latitude"));
                double nestedLng = firstNonZero(number(d, "lng"), number(d, "longitude"));
                if (nestedLat != 0 && nestedLng != 0) return new double[]{nestedLat, nestedLng};
            }
        }
        return null;
    }

    private double firstNonZero(double... values) {
        for (double v : values) if (v != 0) return v;
        return 0;
    }

    private String csvEscape(Object value) {
        if (value == null) return "";
        String s = String.valueOf(value);
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }
}
