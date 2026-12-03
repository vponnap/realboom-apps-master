package com.rider.admin.analytics.service;



import com.rider.admin.shared.money.Money;
import java.math.BigDecimal;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.admin.driver.model.Driver;
import com.rider.admin.integration.customer.CustomerServiceClient;
import com.rider.admin.integration.dispatch.DispatchServiceClient;
import com.rider.admin.integration.ride.RideServiceClient;
import com.rider.admin.integration.ride.RideStatusCount;
import com.rider.admin.shared.enums.DriverStatus;
import com.rider.admin.shared.persistence.DocQuery;
import com.rider.admin.shared.persistence.DocumentStore;
import com.rider.admin.vehicle.model.Vehicle;
import com.rider.admin.vendor.model.Vendor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Dashboard and report numbers computed from ride data, with Dispatch up and down. */
class AnalyticsServiceTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private DocumentStore store;
    private RideServiceClient rides;
    private DispatchServiceClient dispatch;
    private CustomerServiceClient customers;
    private AnalyticsService service;
    private final List<JsonNode> rideNodes = new ArrayList<>();

    @BeforeEach
    void setUp() {
        store = mock(DocumentStore.class);
        rides = mock(RideServiceClient.class);
        dispatch = mock(DispatchServiceClient.class);
        customers = mock(CustomerServiceClient.class);
        Clock clock = Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC);
        service = new AnalyticsService(store, rides, dispatch, customers, clock);
        // RideService's answers, simulated over the same ride list: the internal list keeps rides created in
        // [from, to], and the status aggregate is a GROUP BY status, cancelledBy over the window.
        when(rides.findAllRaw(any(), any())).thenAnswer(inv -> inWindow(inv.getArgument(0), inv.getArgument(1)));
        when(rides.statusCounts(any(), any())).thenAnswer(inv -> grouped(inWindow(inv.getArgument(0), inv.getArgument(1))));
        when(store.count(any(), any())).thenReturn(0L);
    }

    private static JsonNode ride(String id, String customer, String status, String cancelledBy, Instant at,
                                 double finalFare, double estimated, String address, double lat, double lng) {
        var n = JSON.createObjectNode();
        n.put("id", id);
        if (customer != null) n.put("customerId", customer);
        n.put("status", status);
        if (cancelledBy != null) n.put("cancelledBy", cancelledBy);
        n.put("createdAt", at.toString());
        n.put("finalFare", finalFare);
        n.put("estimatedFare", estimated);
        if (address != null) n.put("pickupAddress", address);
        n.put("pickupLat", lat);
        n.put("pickupLng", lng);
        return n;
    }

    private List<JsonNode> inWindow(Instant from, Instant to) {
        return rideNodes.stream().filter(n -> {
            // A ride with no creation time never matches a window filter, but an unbounded list returns it.
            if (!n.hasNonNull("createdAt")) return from == null && to == null;
            Instant at = Instant.parse(n.path("createdAt").asText());
            return (from == null || !at.isBefore(from)) && (to == null || !at.isAfter(to));
        }).toList();
    }

    private static List<RideStatusCount> grouped(List<JsonNode> nodes) {
        Map<List<String>, Long> groups = new LinkedHashMap<>();
        for (JsonNode n : nodes) {
            String cancelledBy = n.hasNonNull("cancelledBy") ? n.get("cancelledBy").asText() : null;
            groups.merge(java.util.Arrays.asList(n.path("status").asText(), cancelledBy), 1L, Long::sum);
        }
        return groups.entrySet().stream()
                .map(e -> new RideStatusCount(e.getKey().get(0), e.getKey().get(1), e.getValue())).toList();
    }

    private JsonNode json(String text) {
        try {
            return JSON.readTree(text);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void summaryUsesDispatchCountsWhenAvailable() {
        when(dispatch.stats(null, null)).thenReturn(json("{\"total\":10,\"byStatus\":{\"SUSPENDED\":3}}"));
        rideNodes.add(ride("1", "u1", "CLOSED", null, Instant.now(), 100, 90, "A, B", 1, 1));
        rideNodes.add(ride("2", "u2", "CREATED", null, Instant.now(), 0, 90, "A, B", 1, 1));

        Map<String, Object> s = service.getSummary();

        assertThat(s).containsEntry("totalDrivers", 10L).containsEntry("activeDrivers", 7L)
                .containsEntry("totalRides", 2).containsEntry("completedRides", 1L);
    }

    @Test
    void summaryFallsBackToRegistryWhenDispatchIsDown() {
        when(dispatch.stats(any(), any())).thenThrow(new IllegalStateException("down"));
        when(store.count(eq(Driver.class), any())).thenReturn(4L);

        Map<String, Object> s = service.getSummary();

        assertThat(s).containsEntry("totalDrivers", 4L).containsEntry("activeDrivers", 4L)
                .containsEntry("totalRides", 0);
    }

    @Test
    void dashboardCountsTodayRevenueCancellationsAndAlerts() {
        Instant now = Instant.now();
        when(dispatch.stats(any(), any())).thenReturn(json("{\"online\":1,\"createdBetween\":2}"));
        rideNodes.add(ride("1", "u1", "CLOSED", null, now, 200, 150, "A, B", 1, 1));
        rideNodes.add(ride("2", "u2", "CANCELLED", "CUSTOMER", now, 0, 50, "A, B", 1, 1));
        rideNodes.add(ride("3", "u3", "ONGOING", null, now, 0, 80, "A, B", 1, 1));
        rideNodes.add(ride("4", "u4", "ONGOING", null, now.minus(5, ChronoUnit.DAYS), 0, 80, "A, B", 1, 1));

        Map<String, Object> d = service.getDashboardSummary();

        @SuppressWarnings("unchecked") Map<String, Object> today = (Map<String, Object>) d.get("today");
        assertThat(today).containsEntry("total_rides", 3).containsEntry("cancellations", 1L)
                .containsEntry("revenue", inr("280")).containsEntry("new_driver_signups", 2L);
        @SuppressWarnings("unchecked") Map<String, Object> live = (Map<String, Object>) d.get("live");
        assertThat(live).containsEntry("active_drivers", 1L).containsEntry("live_rides", 2L);
        @SuppressWarnings("unchecked") List<Map<String, Object>> alerts = (List<Map<String, Object>>) d.get("alerts");
        assertThat(alerts).hasSize(1);
        assertThat(alerts.get(0)).containsEntry("type", "driver_deficit").containsEntry("deficit_pct", 100L);
        assertThat((List<?>) d.get("ride_hour_data")).hasSize(12);
        assertThat((List<?>) d.get("status_breakdown")).hasSize(4);
    }

    @Test
    void dashboardWithoutDispatchAndWithoutRidesIsAllZeros() {
        when(dispatch.stats(any(), any())).thenThrow(new IllegalStateException("down"));
        when(store.count(eq(Driver.class), any())).thenReturn(5L);

        Map<String, Object> d = service.getDashboardSummary();

        @SuppressWarnings("unchecked") Map<String, Object> today = (Map<String, Object>) d.get("today");
        assertThat(today).containsEntry("total_rides", 0).containsEntry("avg_fare", inr("0")).containsEntry("new_driver_signups", 5L);
        assertThat((List<?>) d.get("alerts")).isEmpty();
    }

    @Test
    void rideAnalyticsSplitsCancellationsAndBucketsByDayAndHour() {
        Instant t = Instant.parse("2026-06-10T08:30:00Z");
        rideNodes.add(ride("1", "u1", "CLOSED", null, t, 100, 0, "A", 1, 1));
        rideNodes.add(ride("2", "u2", "CANCELLED", "CUSTOMER", t, 0, 0, "A", 1, 1));
        rideNodes.add(ride("3", "u3", "CANCELLED", "DRIVER", t.plus(1, ChronoUnit.DAYS), 0, 0, "A", 1, 1));
        rideNodes.add(ride("4", "u4", "CANCELLED", "SYSTEM", t, 0, 0, "A", 1, 1));

        Map<String, Object> r = service.getRideAnalytics(null, null);

        assertThat(r).containsEntry("total_rides", 4L).containsEntry("completed", 1L).containsEntry("avg_fare", inr("100"))
                .containsEntry("cancelled_user_pct", 25.0).containsEntry("cancelled_driver_pct", 25.0);
        @SuppressWarnings("unchecked") List<Map<String, Object>> daily = (List<Map<String, Object>>) r.get("daily_rides");
        assertThat(daily).extracting(m -> m.get("date")).containsExactly("2026-06-10", "2026-06-11");
        assertThat((List<?>) r.get("peak_hours")).hasSize(2);
    }

    @Test
    void rideAnalyticsWithNoRidesIsZero() {
        Map<String, Object> r = service.getRideAnalytics(null, null);
        assertThat(r).containsEntry("total_rides", 0L).containsEntry("cancelled_user_pct", 0.0);
    }

    @Test
    void revenueAnalyticsAppliesCommissionAndGstAndTrendWindows() {
        Instant t = Instant.parse("2026-06-10T08:30:00Z");
        rideNodes.add(ride("1", "u1", "CLOSED", null, t, 1000, 0, "A", 1, 1));
        rideNodes.add(ride("2", "u2", "CANCELLED", "CUSTOMER", t, 500, 0, "A", 1, 1));
        var noDate = JSON.createObjectNode();
        noDate.put("id", "5");
        noDate.put("status", "CLOSED");
        rideNodes.add(noDate);

        for (long days : new long[] {7, 60, 200}) {
            Map<String, Object> r = service.getRevenueAnalytics(t, t.plus(days, ChronoUnit.DAYS));
            @SuppressWarnings("unchecked") Map<String, Object> sum = (Map<String, Object>) r.get("summary");
            assertThat(sum).containsEntry("gross_revenue", inr("1000")).containsEntry("platform_commission", inr("150"))
                    .containsEntry("net_revenue", inr("850")).containsEntry("gst_collected", inr("27"));
            assertThat((List<?>) r.get("trend")).hasSize(1);
        }
        assertThat((List<?>) service.getRevenueAnalytics(null, null).get("trend")).hasSize(1);
    }

    @Test
    void driverLeaderboardMergesDispatchRegistryRatingsAndVendorCity() {
        Driver known = new Driver();
        known.setPhoneNumber("+911");
        known.setFullName("Known Name");
        known.setVendorDriver(true);
        known.setVendorId("v1");
        Driver unknownToDispatch = new Driver();
        unknownToDispatch.setPhoneNumber("+912");
        Driver noPhone = new Driver();
        noPhone.setFullName("Nophone");
        when(store.find(eq(Driver.class), any(DocQuery.class))).thenReturn(List.of(known, unknownToDispatch, noPhone));
        Vendor vendor = new Vendor();
        vendor.setId("v1");
        vendor.setCity("Pune");
        when(store.find(eq(Vendor.class), any(DocQuery.class))).thenReturn(List.of(vendor));
        when(store.countBy(eq(Driver.class), eq("status"), any(DocQuery.class), anyInt()))
                .thenReturn(List.of(Map.entry("ACTIVE", 2L), Map.entry("SUSPENDED", 1L)));

        when(dispatch.driversPage(null, 0, 100)).thenReturn(json(
                "{\"content\":[{\"id\":\"d1\",\"phoneNumber\":\"+911\"},{\"id\":\"d2\",\"phoneNumber\":\"+999\",\"name\":\"DN\",\"city\":\"Goa\"},{\"id\":\"d3\"}]}"));
        when(dispatch.eventSummary(any())).thenReturn(Map.of(
                "d1", json("{\"accepted\":3,\"declined\":1}"), "d2", json("{\"accepted\":1}")));
        when(customers.driverRatings(any())).thenReturn(Map.of("d1", json("{\"averageRating\":4.5,\"ratingCount\":7}")));

        Map<String, Object> out = service.getDriverAnalytics();

        @SuppressWarnings("unchecked") List<Map<String, Object>> data = (List<Map<String, Object>>) out.get("data");
        // three dispatch drivers, plus the two registry drivers dispatch does not know (the one with a seen phone is merged)
        assertThat(data).hasSize(5);
        Map<String, Object> first = data.get(0);
        assertThat(first).containsEntry("name", "Known Name").containsEntry("city", "Pune").containsEntry("total_rides", 3L)
                .containsEntry("avg_rating", 4.5).containsEntry("feedback_count", 7).containsEntry("acceptance_rate", 0.75);
        assertThat(data).extracting(m -> m.get("name")).contains("DN", "+912", "Nophone");
        assertThat(out).containsKeys("ACTIVE", "SUSPENDED").containsEntry("ACTIVE", 2L).containsEntry("SUSPENDED", 1L)
                .containsEntry("DOCS_REJECTED", 0L);
        verify(store, never()).count(eq(Driver.class), any());
        assertThat(out.keySet()).hasSize(DriverStatus.values().length + 1);
    }

    @Test
    void driverLeaderboardFallsBackToRegistryWhenDispatchIsDown() {
        Driver d = new Driver();
        d.setPhoneNumber("+91");
        when(store.find(eq(Driver.class), any(DocQuery.class))).thenReturn(List.of(d));
        when(dispatch.driversPage(any(), anyInt(), anyInt())).thenThrow(new IllegalStateException("down"));

        Map<String, Object> out = service.getDriverAnalytics();

        @SuppressWarnings("unchecked") List<Map<String, Object>> data = (List<Map<String, Object>>) out.get("data");
        assertThat(data).hasSize(1);
        assertThat(data.get(0)).containsEntry("name", "+91").containsEntry("total_rides", 0L);
    }

    @Test
    void vendorAnalyticsReportsUtilisationAndFallsBackToOwnerName() {
        Vendor a = new Vendor();
        a.setId("a");
        a.setBusinessName("Acme");
        a.setTotalVehicles(4);
        Vendor b = new Vendor();
        b.setId("b");
        b.setOwnerName("Owner B");
        when(store.find(eq(Vendor.class), any(DocQuery.class), any(Sort.class), anyInt(), anyLong())).thenReturn(List.of(a, b));
        when(store.countBy(eq(Vehicle.class), eq("vendorId"), any(DocQuery.class), anyInt()))
                .thenReturn(List.of(Map.entry("a", 1L), Map.entry("b", 1L)));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> data = (List<Map<String, Object>>) service.getVendorAnalytics().get("data");

        assertThat(data.get(0)).containsEntry("company_name", "Acme").containsEntry("fleet_utilisation_pct", 25.0);
        assertThat(data.get(1)).containsEntry("company_name", "Owner B").containsEntry("total_vehicles", 1)
                .containsEntry("fleet_utilisation_pct", 100.0);
        verify(store, never()).count(eq(Vehicle.class), any());
    }

    @Test
    void dashboardCountsEqualCountingEveryRideInMemory() {
        Instant now = Instant.now();
        Instant old = now.minus(40, ChronoUnit.DAYS);
        when(dispatch.stats(any(), any())).thenReturn(json("{\"online\":2,\"createdBetween\":0}"));
        // every UI bucket, every cancelledBy variant, today and long ago
        String[][] fixture = {
                {"CLOSED", null}, {"RIDE_COMPLETED", null}, {"PAYMENT_PENDING", null}, {"PAYMENT_FAILED", null},
                {"CANCELLED", "CUSTOMER"}, {"CANCELLED", "customer"}, {"CANCELLED", "DRIVER"}, {"CANCELLED", "ADMIN"},
                {"EXPIRED", null}, {"NO_DRIVER", null}, {"SEARCHING", null}, {"RIDE_STARTED", null},
                {"DRIVER_ACCEPTED", null}, {"SCHEDULED", null}, {"CREATED", null}};
        int id = 0;
        for (String[] f : fixture) {
            rideNodes.add(ride("t" + id, "u" + id, f[0], f[1], now, 100, 90, "A, B", 1, 1));
            rideNodes.add(ride("o" + id, "u" + id, f[0], f[1], old, 100, 90, "A, B", 1, 1));
            id++;
        }

        Map<String, Object> d = service.getDashboardSummary();

        // by hand, over all 30 rides (as the old per-ride code counted them):
        // completed = CLOSED, RIDE_COMPLETED, PAYMENT_PENDING, PAYMENT_FAILED -> 4 x 2
        // in progress (live) = SEARCHING, RIDE_STARTED, DRIVER_ACCEPTED -> 3 x 2; open adds SCHEDULED, CREATED -> 5 x 2
        // cancelled = CANCELLED x4, EXPIRED, NO_DRIVER -> 6 x 2; by customer 2 x 2 (any case), by driver 1 x 2
        @SuppressWarnings("unchecked") Map<String, Object> live = (Map<String, Object>) d.get("live");
        assertThat(live).containsEntry("live_rides", 6L);
        @SuppressWarnings("unchecked") List<Map<String, Object>> breakdown = (List<Map<String, Object>>) d.get("status_breakdown");
        assertThat(breakdown).extracting(m -> m.get("name"), m -> m.get("value")).containsExactly(
                org.assertj.core.groups.Tuple.tuple("Completed", 8L),
                org.assertj.core.groups.Tuple.tuple("In Progress", 10L),
                org.assertj.core.groups.Tuple.tuple("Cancelled by User", 4L),
                org.assertj.core.groups.Tuple.tuple("Cancelled by Driver", 8L));
        @SuppressWarnings("unchecked") Map<String, Object> today = (Map<String, Object>) d.get("today");
        // today only: 15 rides, 6 of them cancelled, revenue = 9 x 100
        assertThat(today).containsEntry("total_rides", 15).containsEntry("cancellations", 6L).containsEntry("revenue", inr("900"));
        @SuppressWarnings("unchecked") List<Map<String, Object>> alerts = (List<Map<String, Object>>) d.get("alerts");
        assertThat(alerts).singleElement().satisfies(a -> assertThat(a).containsEntry("deficit_pct", 200L));
        // all-time numbers come from the aggregate; only today's window is listed
        verify(rides).statusCounts(null, null);
        verify(rides, never()).findAllRaw(null, null);
    }

    @Test
    void customerAnalyticsCountsDauMauRetentionAndLtv() {
        Instant now = Instant.now();
        rideNodes.add(ride("1", "u1", "CLOSED", null, now.minus(1, ChronoUnit.HOURS), 100, 0, "A", 1, 1));
        rideNodes.add(ride("2", "u1", "CLOSED", null, now.minus(3, ChronoUnit.DAYS), 300, 0, "A", 1, 1));
        rideNodes.add(ride("3", "u2", "CLOSED", null, now.minus(2, ChronoUnit.DAYS), 200, 0, "A", 1, 1));
        rideNodes.add(ride("4", "u3", "CLOSED", null, now.minus(90, ChronoUnit.DAYS), 50, 0, "A", 1, 1));
        rideNodes.add(ride("5", null, "CLOSED", null, now, 50, 0, "A", 1, 1));

        Map<String, Object> c = service.getCustomerAnalytics();

        assertThat(c).containsEntry("mau", 2).containsEntry("retention_rate", 50.0).containsEntry("avg_ltv", inr("300.00"));
        assertThat((Integer) c.get("dau")).isLessThanOrEqualTo(1);
        assertThat((List<?>) c.get("trend")).isNotEmpty();
    }

    @Test
    void customerAnalyticsWithNoRidesIsZero() {
        Map<String, Object> c = service.getCustomerAnalytics();
        assertThat(c).containsEntry("mau", 0).containsEntry("retention_rate", 0.0).containsEntry("avg_ltv", inr("0.00"));
    }

    @Test
    void zoneAnalyticsRanksZonesWithCentroidsAndSkipsUnknown() {
        Instant t = Instant.now();
        rideNodes.add(ride("1", "u", "CLOSED", null, t, 1, 0, "Indiranagar, Bangalore", 12.0, 77.0));
        rideNodes.add(ride("2", "u", "CLOSED", null, t, 1, 0, "Indiranagar, Bangalore", 14.0, 79.0));
        rideNodes.add(ride("3", "u", "CLOSED", null, t, 1, 0, "Koramangala", 0, 0));
        rideNodes.add(ride("4", "u", "CLOSED", null, t, 1, 0, "AB", 1, 1));
        rideNodes.add(ride("5", "u", "CLOSED", null, t, 1, 0, null, 1, 1));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> data = (List<Map<String, Object>>) service.getZoneAnalytics().get("data");

        assertThat(data).hasSize(2);
        assertThat(data.get(0)).containsEntry("zone_name", "Indiranagar").containsEntry("ride_count", 2L)
                .containsEntry("intensity", 1.0).containsEntry("lat", 13.0).containsEntry("lng", 78.0);
        assertThat(data.get(1)).containsEntry("zone_name", "Koramangala").doesNotContainKey("lat");
    }

    @Test
    void exportCsvProducesAHeaderPerTabAndEscapesCommas() {
        Instant t = Instant.parse("2026-06-10T08:30:00Z");
        rideNodes.add(ride("1", "u1", "CLOSED", null, t, 100, 0, "Zone, X", 1, 1));
        Driver d = new Driver();
        d.setFullName("Smith, John");
        when(store.find(eq(Driver.class), any(DocQuery.class))).thenReturn(List.of(d));
        when(dispatch.driversPage(any(), anyInt(), anyInt())).thenReturn(null);
        when(store.find(eq(Vendor.class), any(DocQuery.class), any(Sort.class), anyInt(), anyLong())).thenReturn(List.of());

        assertThat(service.exportCsv("revenue", null, null)).startsWith("Period,Gross Revenue").contains("100");
        assertThat(service.exportCsv("rides", null, null)).startsWith("Date,Ride Count").contains("2026-06-10,1");
        assertThat(service.exportCsv("drivers", null, null)).startsWith("Name,City").contains("\"Smith, John\"");
        assertThat(service.exportCsv("vendors", null, null)).startsWith("Company Name");
        assertThat(service.exportCsv("zones", null, null)).startsWith("Zone Name").contains("Zone");
        assertThat(service.exportCsv("customers", null, null)).startsWith("DAU,MAU");
        assertThat(service.exportCsv(null, null, null)).startsWith("Metric,Value").contains("totalRides,1");
        assertThat(service.exportCsv("unknown", null, null)).startsWith("Metric,Value");
    }

    /** An amount as the API answers it: {code: INR, value} at two decimals. */
    private static Money inr(String value) {
        return Money.of(new BigDecimal(value), "INR");
    }
}
