package com.rider.rideservice.controller;

import java.math.BigDecimal;
import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.entity.RideLifecycleEntryEntity;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.events.EventBusPublisher;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideLifecycleEntryRepository;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.service.RideLockService;
import com.rider.rideservice.websocket.RideEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP-level contract for the Rider_AdminAPI mutation endpoints: service-token auth, raw
 * RideResponse body, 404/409/400 mapping through GlobalExceptionHandler, and the persisted
 * ADMIN lifecycle audit row. H2 in Postgres mode (same setup as RideServiceApplicationTests);
 * Redis lock and outbound publishers mocked so no live infra is needed.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InternalAdminRideControllerTest {

    private static final String TOKEN = "test-service-token";
    private static final String BASE = "/api/v1/internal/admin/rides/";

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:rideservice-admin;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.H2Dialect");
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("spring.data.redis.host", () -> "localhost");
        registry.add("rider.websocket-relay.enabled", () -> "false");
        registry.add("rider.outbox.enabled", () -> "false");
        registry.add("rider.internal.service-token", () -> TOKEN);
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private RideRequestRepository rideRequestRepository;
    @Autowired private RideLifecycleEntryRepository lifecycleEntryRepository;

    @MockBean private RideLockService rideLockService;
    @MockBean private RideEventPublisher rideEventPublisher;
    @MockBean private NmsServiceClient nmsServiceClient;
    @MockBean private EventBusPublisher eventBusPublisher;

    @BeforeEach
    void setUp() {
        when(rideLockService.withLock(anyString(), any()))
                .thenAnswer(inv -> ((Supplier<?>) inv.getArgument(1)).get());
    }

    private String ride(RideStatus status) {
        String id = UUID.randomUUID().toString();
        rideRequestRepository.save(RideRequestEntity.builder()
                .id(id).customerId("cust-1").driverId("drv-old").vehicleType("BIKE")
                .estimatedFare(new BigDecimal("100.00")).status(status).createdAt(LocalDateTime.now()).build());
        return id;
    }

    private MockHttpServletRequestBuilder authed(MockHttpServletRequestBuilder req, String json) {
        return req.header("X-Rider-Service-Token", TOKEN).contentType(MediaType.APPLICATION_JSON).content(json);
    }

    @Test
    void cancel_withoutServiceToken_unauthorized() throws Exception {
        mockMvc.perform(post(BASE + ride(RideStatus.SEARCHING) + "/cancel")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cancel_success_returnsRideAndWritesAdminAudit() throws Exception {
        String id = ride(RideStatus.DRIVER_ACCEPTED);
        mockMvc.perform(authed(post(BASE + id + "/cancel"), "{\"reason\":\"fraud\",\"adminUserId\":\"admin-7\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledBy").value("ADMIN"))
                .andExpect(jsonPath("$.cancellationReason").value("fraud"));

        List<RideLifecycleEntryEntity> entries = lifecycleEntryRepository.findByRideIdOrderByOccurredAtAsc(id);
        RideLifecycleEntryEntity last = entries.get(entries.size() - 1);
        assertEquals("ADMIN_CANCELLED", last.getEventName());
        assertEquals("ADMIN", last.getActorRole());
        assertEquals("admin-7", last.getActorId());
        assertEquals("DRIVER_ACCEPTED", last.getFromStatus());
        assertEquals("CANCELLED", last.getToStatus());
        assertTrue(last.getMetadataJson().contains("fraud"));
    }

    @Test
    void cancel_alreadyCancelled_conflict() throws Exception {
        mockMvc.perform(authed(post(BASE + ride(RideStatus.CANCELLED) + "/cancel"), "{\"reason\":\"x\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(false))
                .andExpect(jsonPath("$.errorMsg").exists());
    }

    @Test
    void unknownRide_notFound_forMutationAndGet() throws Exception {
        mockMvc.perform(authed(post(BASE + "missing/cancel"), "{\"reason\":\"x\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(BASE + "missing").header("X-Rider-Service-Token", TOKEN))
                .andExpect(status().isNotFound());
    }

    @Test
    void reassign_success_and_startedRideConflict() throws Exception {
        String id = ride(RideStatus.SEARCHING);
        mockMvc.perform(authed(post(BASE + id + "/reassign"), "{\"driverId\":\"drv-new\",\"reason\":\"r\",\"adminUserId\":\"a\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.driverId").value("drv-new"))
                .andExpect(jsonPath("$.status").value("DRIVER_ASSIGNED"));
        mockMvc.perform(authed(post(BASE + ride(RideStatus.RIDE_STARTED) + "/reassign"), "{\"driverId\":\"drv-new\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void overrideFare_success_and_activeRideConflict() throws Exception {
        String id = ride(RideStatus.CLOSED);
        mockMvc.perform(authed(post(BASE + id + "/override-fare"), "{\"amount\":75.5,\"reason\":\"r\",\"adminUserId\":\"a\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.finalFare.value").value(75.5))
                .andExpect(jsonPath("$.status").value("CLOSED"));
        mockMvc.perform(authed(post(BASE + ride(RideStatus.SEARCHING) + "/override-fare"), "{\"amount\":75.5}"))
                .andExpect(status().isConflict());
    }

    @Test
    void forceComplete_success_and_expiredConflict() throws Exception {
        String id = ride(RideStatus.RIDE_STARTED);
        mockMvc.perform(authed(post(BASE + id + "/force-complete"), "{\"reason\":\"r\",\"adminUserId\":\"a\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RIDE_COMPLETED"))
                .andExpect(jsonPath("$.finalFare.value").value(100.0));
        mockMvc.perform(authed(post(BASE + ride(RideStatus.EXPIRED) + "/force-complete"), "{\"reason\":\"r\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void paymentStatus_success_and_invalidValueBadRequest() throws Exception {
        String id = ride(RideStatus.PAYMENT_PENDING);
        mockMvc.perform(authed(post(BASE + id + "/payment-status"), "{\"paymentStatus\":\"SUCCESS\",\"paymentMethod\":\"UPI\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.paymentMethod").value("UPI"));
        mockMvc.perform(authed(post(BASE + id + "/payment-status"), "{\"paymentStatus\":\"REFUNDED\"}"))
                .andExpect(status().isBadRequest());
    }

    private void statsRide(RideStatus status, String cancelledBy, String tenantId, LocalDateTime createdAt) {
        rideRequestRepository.save(RideRequestEntity.builder()
                .id(UUID.randomUUID().toString()).customerId("cust-s").vehicleType("BIKE")
                .estimatedFare(new BigDecimal("10.00")).status(status).cancelledBy(cancelledBy).tenantId(tenantId)
                .createdAt(createdAt).build());
    }

    @Test
    void statusCounts_withoutServiceToken_unauthorized() throws Exception {
        mockMvc.perform(get(BASE + "status-counts")).andExpect(status().isUnauthorized());
    }

    @Test
    void statusCounts_groupsByStatusAndCancelledBy_withinTheWindowAndTheCallersOrganization() throws Exception {
        LocalDateTime day = LocalDateTime.of(2001, 3, 4, 10, 0);
        statsRide(RideStatus.CLOSED, null, "org-stats-a", day);
        statsRide(RideStatus.CLOSED, null, "org-stats-a", day.plusHours(1));
        statsRide(RideStatus.CANCELLED, "CUSTOMER", "org-stats-a", day);
        statsRide(RideStatus.CANCELLED, "DRIVER", "org-stats-a", day);
        statsRide(RideStatus.RIDE_STARTED, null, null, day);              // no organization: visible, as in the list
        statsRide(RideStatus.CLOSED, null, "org-stats-b", day);           // another organization: never counted
        statsRide(RideStatus.CLOSED, null, "org-stats-a", day.minusDays(1)); // outside the window

        mockMvc.perform(get(BASE + "status-counts").header("X-Rider-Service-Token", TOKEN)
                        .header("X-Tenant-Id", "org-stats-a")
                        .param("from", "2001-03-04").param("to", "2001-03-04"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[?(@.status == 'CLOSED' && @.cancelledBy == null)].count").value(2))
                .andExpect(jsonPath("$[?(@.status == 'CANCELLED' && @.cancelledBy == 'CUSTOMER')].count").value(1))
                .andExpect(jsonPath("$[?(@.status == 'CANCELLED' && @.cancelledBy == 'DRIVER')].count").value(1))
                .andExpect(jsonPath("$[?(@.status == 'RIDE_STARTED')].count").value(1));

        // organization B sees only its own ride plus the unowned one
        mockMvc.perform(get(BASE + "status-counts").header("X-Rider-Service-Token", TOKEN)
                        .header("X-Tenant-Id", "org-stats-b")
                        .param("from", "2001-03-04").param("to", "2001-03-04"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.status == 'CLOSED')].count").value(1))
                .andExpect(jsonPath("$[?(@.status == 'RIDE_STARTED')].count").value(1));
    }

    private String disputedRide(String tenant, com.rider.rideservice.model.DisputeStatus disputeStatus) {
        String id = UUID.randomUUID().toString();
        rideRequestRepository.save(RideRequestEntity.builder()
                .id(id).customerId("cust-" + id).driverId("drv-" + id).vehicleType("BIKE").tenantId(tenant)
                .estimatedFare(new BigDecimal("100.00")).finalFare(new BigDecimal("100.00"))
                .status(RideStatus.PAYMENT_PENDING).paymentMethod("Wallet").createdAt(LocalDateTime.now())
                .disputeStatus(disputeStatus).disputeReason(com.rider.rideservice.model.DisputeReason.EARLY_DROP_TIMEOUT)
                .disputeOpenedAt(java.time.Instant.now()).build());
        return id;
    }

    @Test
    void disputes_areListedForTheCallersOrganizationOnly() throws Exception {
        String mine = disputedRide("org-disp-a", com.rider.rideservice.model.DisputeStatus.OPEN);
        disputedRide("org-disp-a", com.rider.rideservice.model.DisputeStatus.RESOLVED_ACCEPTED);
        String theirs = disputedRide("org-disp-b", com.rider.rideservice.model.DisputeStatus.OPEN);

        mockMvc.perform(get(BASE + "disputes").header("X-Rider-Service-Token", TOKEN).header("X-Tenant-Id", "org-disp-a"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(mine))
                .andExpect(jsonPath("$.content[0].disputeStatus").value("OPEN"))
                .andExpect(jsonPath("$.content[0].disputeReason").value("EARLY_DROP_TIMEOUT"));
        mockMvc.perform(get(BASE + "disputes").header("X-Rider-Service-Token", TOKEN).header("X-Tenant-Id", "org-disp-b")
                        .param("status", "ALL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(theirs));
        mockMvc.perform(get(BASE + "disputes").header("X-Rider-Service-Token", TOKEN).param("status", "NOPE"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(BASE + "disputes")).andExpect(status().isUnauthorized());
    }

    @Test
    void disputes_resolveAsTheStaffMember_andAnotherOrganizationsRideIsNotFound() throws Exception {
        String id = disputedRide("org-disp-c", com.rider.rideservice.model.DisputeStatus.OPEN);
        String adjust = "{\"resolution\":\"ADJUST\",\"finalFare\":80,\"note\":\"short trip\"}";

        mockMvc.perform(authed(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch(BASE + id + "/dispute"), adjust).header("X-Tenant-Id", "org-disp-d").header("X-User-Id", "ops-1"))
                .andExpect(status().isNotFound());
        mockMvc.perform(authed(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch(BASE + id + "/dispute"), adjust).header("X-Tenant-Id", "org-disp-c"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(authed(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch(BASE + id + "/dispute"), adjust).header("X-Tenant-Id", "org-disp-c").header("X-User-Id", "ops-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disputeStatus").value("RESOLVED_ADJUSTED"))
                .andExpect(jsonPath("$.finalFare.value").value(80.00))
                .andExpect(jsonPath("$.disputeResolvedBy").value("ops-1"))
                .andExpect(jsonPath("$.disputeNote").value("short trip"));

        List<RideLifecycleEntryEntity> entries = lifecycleEntryRepository.findByRideIdOrderByOccurredAtAsc(id);
        RideLifecycleEntryEntity last = entries.get(entries.size() - 1);
        assertEquals("dispute_resolved", last.getEventName());
        assertEquals("ADMIN", last.getActorRole());
        assertEquals("ops-1", last.getActorId());

        mockMvc.perform(authed(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch(BASE + id + "/dispute"), "{\"resolution\":\"ACCEPT\"}").header("X-User-Id", "ops-1"))
                .andExpect(status().isConflict());
    }

    @Test
    void activeRide_isNoLongerOpen_butTheServiceTokenMayNameTheCustomer() throws Exception {
        mockMvc.perform(get("/api/v1/ride/rides/active").param("customerId", "cust-1"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/ride/rides/active").param("customerId", "cust-nobody")
                        .header("X-Rider-Service-Token", TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.hasActiveRide").value(false));
        mockMvc.perform(get("/api/v1/ride/rides/active").header("X-Rider-Service-Token", TOKEN))
                .andExpect(status().isBadRequest());
    }

    @Test
    void statusCounts_badWindow_badRequest() throws Exception {
        mockMvc.perform(get(BASE + "status-counts").header("X-Rider-Service-Token", TOKEN).param("from", "not-a-date"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void staffSeeTheFixedSplitOfARide() throws Exception {
        String id = ride(RideStatus.CLOSED);
        rideRequestRepository.fixSplit(id, new BigDecimal("15.00"), new BigDecimal("85.00"), "plan-1", 2, LocalDateTime.now());

        mockMvc.perform(get(BASE + id).header("X-Rider-Service-Token", TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.platformFee.value").value(15.00))
                .andExpect(jsonPath("$.driverShare.value").value(85.00));
    }
}
