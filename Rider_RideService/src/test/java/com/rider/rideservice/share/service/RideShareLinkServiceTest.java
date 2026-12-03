package com.rider.rideservice.share.service;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.dto.DriverPosition;
import com.rider.rideservice.config.RideServiceProperties;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.config.ShareLinkProperties;
import com.rider.rideservice.config.ShareLinkSettings;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.events.RideLifecycleEvent;
import com.rider.rideservice.share.repository.RideShareLinkRepository;
import com.rider.rideservice.location.dto.RideLastLocation;
import com.rider.rideservice.location.service.RideLastLocationStore;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.service.RideLifecycleLogger;
import com.rider.rideservice.service.RideService;
import com.rider.rideservice.share.ShareLinkConstants;
import com.rider.rideservice.share.dto.PublicTrackResponse;
import com.rider.rideservice.share.dto.ShareDriverInfo;
import com.rider.rideservice.share.dto.ShareLinkResponse;
import com.rider.rideservice.share.entity.RideShareLinkEntity;
import com.rider.rideservice.shared.exception.RideErrorCodes;
import com.rider.rideservice.shared.exception.RideRuleException;
import com.rider.rideservice.support.MutableClock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Share links: create / repeat / revoke / expiry / ended / unknown token / organization isolation (contract 7.4). */
class RideShareLinkServiceTest {

    private static final String RIDE_ID = "ride-1";
    private static final String TENANT = "org-a";
    private static final String CITY = "BLR";
    private static final Instant NOW = Instant.parse("2026-11-04T10:00:00Z");
    private static final AuthPrincipal CUSTOMER = new AuthPrincipal("cust-1", "CUSTOMER", TENANT);

    private InMemoryShareLinkRepository links;
    private RideService rideService;
    private RideRequestRepository rides;
    private RideSettings settings;
    private RideLifecycleLogger logger;
    private RideLastLocationStore lastLocation;
    private LocationServiceClient location;
    private ShareDriverCache drivers;
    private MutableClock clock;
    private RideShareLinkService service;
    private RideRequestEntity ride;

    @BeforeEach
    void setUp() {
        links = new InMemoryShareLinkRepository();
        rideService = mock(RideService.class);
        rides = mock(RideRequestRepository.class);
        settings = spy(new RideSettings(new RideServiceProperties(null, null, null, null, null)));
        logger = mock(RideLifecycleLogger.class);
        lastLocation = mock(RideLastLocationStore.class);
        location = mock(LocationServiceClient.class);
        drivers = mock(ShareDriverCache.class);
        clock = new MutableClock(NOW);
        service = new RideShareLinkService(rideService, rides, links, settings, logger, lastLocation, location,
                drivers, clock, new ShareLinkProperties(null));
        configured("https://ride.example.com/", 6, 10);
        ride = RideRequestEntity.builder().id(RIDE_ID).customerId("cust-1").driverId("drv-1").tenantId(TENANT)
                .cityCode(CITY).status(RideStatus.RIDE_STARTED).vehicleType("CAB_ECONOMY")
                .pickupLat(12.97).pickupLng(77.59).pickupAddress("MG Road")
                .dropLat(13.07).dropLng(77.59).dropAddress("Airport").otp("4321").build();
        when(rideService.getRide(RIDE_ID)).thenReturn(ride);
        when(rides.findByIdIgnoringTenant(RIDE_ID)).thenReturn(Optional.of(ride));
        when(lastLocation.find(any(), any())).thenReturn(Optional.empty());
        when(location.getDriverPosition(any(), any())).thenReturn(Optional.empty());
        when(drivers.find(any(), any())).thenReturn(Optional.empty());
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private void configured(String baseUrl, int maxHours, int graceMinutes) {
        doReturn(new ShareLinkSettings(baseUrl, maxHours, graceMinutes)).when(settings).shareLinks(CITY, TENANT);
    }

    private static String tokenOf(ShareLinkResponse link) {
        return link.url().substring(link.url().indexOf('#') + 1);
    }

    private static void assertRule(Throwable t, HttpStatus status, String code) {
        assertThat(t).isInstanceOf(RideRuleException.class);
        assertThat(((RideRuleException) t).getStatus()).isEqualTo(status);
        assertThat(((RideRuleException) t).getErrorCode()).isEqualTo(code);
    }

    // ── create ───────────────────────────────────────────────────────────────

    @Test
    void create_issuesATrackLink_storesOnlyTheHash_andAudits() {
        ShareLinkResponse link = service.create(RIDE_ID, CUSTOMER);

        assertThat(link.url()).startsWith("https://ride.example.com/track#");
        String token = tokenOf(link);
        assertThat(token).hasSize(43).matches("[A-Za-z0-9_-]+");
        assertThat(link.expiresAt()).isEqualTo(NOW.plus(Duration.ofHours(6)));
        RideShareLinkEntity row = links.rows.values().iterator().next();
        assertThat(row.getTokenHash()).isEqualTo(ShareTokens.hash(token)).isNotEqualTo(token);
        assertThat(row.getTenantId()).isEqualTo(TENANT);
        assertThat(row.getCustomerId()).isEqualTo("cust-1");
        verify(logger).log(eq(RIDE_ID), eq(ShareLinkConstants.AUDIT_LINK_CREATED), isNull(), isNull(), eq("cust-1"),
                eq("USER"), any(), eq("drv-1"));
    }

    @Test
    void create_again_whileActive_keepsTheSameExpiry_andEveryLinkKeepsWorking() {
        ShareLinkResponse first = service.create(RIDE_ID, CUSTOMER);
        clock.set(NOW.plus(Duration.ofMinutes(30)));

        ShareLinkResponse second = service.create(RIDE_ID, CUSTOMER);

        assertThat(second.expiresAt()).isEqualTo(first.expiresAt());
        assertThat(service.track(tokenOf(first))).isPresent();
        assertThat(service.track(tokenOf(second))).isPresent();
    }

    @Test
    void create_beyondTheActiveLimit_revokesTheOldest() {
        ShareLinkResponse oldest = service.create(RIDE_ID, CUSTOMER);
        for (int i = 1; i < ShareLinkConstants.MAX_ACTIVE_LINKS_PER_RIDE; i++) {
            clock.set(NOW.plusSeconds(i));
            service.create(RIDE_ID, CUSTOMER);
        }
        clock.set(NOW.plusSeconds(100));

        ShareLinkResponse newest = service.create(RIDE_ID, CUSTOMER);

        assertThat(service.track(tokenOf(oldest))).isEmpty();
        assertThat(service.track(tokenOf(newest))).isPresent();
        assertThat(links.findActiveForRide(RIDE_ID, clock.instant())).hasSize(ShareLinkConstants.MAX_ACTIVE_LINKS_PER_RIDE);
    }

    @Test
    void create_onlyByTheRidesRider() {
        assertRule(catchThrowable(() -> service.create(RIDE_ID, new AuthPrincipal("cust-2", "CUSTOMER", TENANT))),
                HttpStatus.FORBIDDEN, RideErrorCodes.RIDE_NOT_RIDE_CUSTOMER);
        assertRule(catchThrowable(() -> service.create(RIDE_ID, new AuthPrincipal("drv-1", "DRIVER", TENANT))),
                HttpStatus.FORBIDDEN, RideErrorCodes.RIDE_NOT_RIDE_CUSTOMER);
        assertThat(links.rows).isEmpty();
    }

    @Test
    void create_withoutABaseUrl_is503NotConfigured() {
        configured(" ", 6, 10);

        assertRule(catchThrowable(() -> service.create(RIDE_ID, CUSTOMER)), HttpStatus.SERVICE_UNAVAILABLE,
                RideErrorCodes.RIDE_SHARE_NOT_CONFIGURED);
    }

    private RideShareLinkService withDeploymentDefault(String defaultBaseUrl) {
        return new RideShareLinkService(rideService, rides, links, settings, logger, lastLocation, location, drivers,
                clock, new ShareLinkProperties(defaultBaseUrl));
    }

    @Test
    void create_withABlankAdminSetting_usesTheDeploymentDefault() {
        configured("", 6, 10);

        ShareLinkResponse link = withDeploymentDefault("https://Ops.Example.com/").create(RIDE_ID, CUSTOMER);

        assertThat(link.url()).matches("https://ops\\.example\\.com/track#[A-Za-z0-9_-]{43}");
        assertThat(links.findByTokenHash(ShareTokens.hash(tokenOf(link)))).isPresent();
        assertThat(link.expiresAt()).isEqualTo(NOW.plus(Duration.ofHours(6)));
    }

    @Test
    void create_withoutLiveConfig_usesTheDeploymentDefault() {
        RideSettings noLiveConfig = new RideSettings(new RideServiceProperties(null, null, null, null, null));
        RideShareLinkService off = new RideShareLinkService(rideService, rides, links, noLiveConfig, logger,
                lastLocation, location, drivers, clock, new ShareLinkProperties("https://ops.example.com"));

        assertThat(off.create(RIDE_ID, CUSTOMER).url()).startsWith("https://ops.example.com/track#");
    }

    @Test
    void create_anAdminSettingWinsOverTheDeploymentDefault() {
        configured("https://ride.example.com/", 6, 10);

        ShareLinkResponse link = withDeploymentDefault("https://ops.example.com").create(RIDE_ID, CUSTOMER);

        assertThat(link.url()).startsWith("https://ride.example.com/track#").doesNotContain("ops.example.com");
    }

    @Test
    void create_outsideTheShareableStatuses_is409() {
        for (RideStatus status : List.of(RideStatus.SEARCHING, RideStatus.PAYMENT_PENDING, RideStatus.CLOSED)) {
            ride.setStatus(status);
            assertRule(catchThrowable(() -> service.create(RIDE_ID, CUSTOMER)), HttpStatus.CONFLICT,
                    RideErrorCodes.RIDE_INVALID_STATE);
        }
        ride.setStatus(RideStatus.EARLY_DROP_REQUESTED);
        assertThat(service.create(RIDE_ID, CUSTOMER)).isNotNull();
        ride.setStatus(RideStatus.DRIVER_ASSIGNED);
        assertThat(service.create(RIDE_ID, CUSTOMER)).isNotNull();
    }

    // ── revoke ───────────────────────────────────────────────────────────────

    @Test
    void revoke_stopsEveryLink_isIdempotent_andAuditsOnce() {
        ShareLinkResponse a = service.create(RIDE_ID, CUSTOMER);
        ShareLinkResponse b = service.create(RIDE_ID, CUSTOMER);

        service.revoke(RIDE_ID, CUSTOMER);
        service.revoke(RIDE_ID, CUSTOMER);

        assertThat(service.track(tokenOf(a))).isEmpty();
        assertThat(service.track(tokenOf(b))).isEmpty();
        verify(logger).log(eq(RIDE_ID), eq(ShareLinkConstants.AUDIT_LINK_REVOKED), isNull(), isNull(), eq("cust-1"),
                eq("USER"), eq(Map.of(ShareLinkConstants.META_REVOKED_COUNT, 2,
                        ShareLinkConstants.META_RIDE_STATUS, "RIDE_STARTED")), eq("drv-1"));
    }

    @Test
    void revoke_onlyByTheRidesRider() {
        assertRule(catchThrowable(() -> service.revoke(RIDE_ID, new AuthPrincipal("cust-2", "CUSTOMER", TENANT))),
                HttpStatus.FORBIDDEN, RideErrorCodes.RIDE_NOT_RIDE_CUSTOMER);
    }

    // ── public read ──────────────────────────────────────────────────────────

    @Test
    void track_live_showsDriverVehicleCachedPositionAndEta_butNoPhoneRiderOtpOrFare() {
        String token = tokenOf(service.create(RIDE_ID, CUSTOMER));
        when(drivers.find("drv-1", TENANT)).thenReturn(Optional.of(
                new ShareDriverInfo("Ravi", "https://img/r.png", "Swift", "KA01AB1234", "CAB_ECONOMY")));
        when(lastLocation.find(RIDE_ID, "drv-1")).thenReturn(Optional.of(new RideLastLocation(12.97, 77.59, 45.0,
                NOW.minusSeconds(4).toEpochMilli(), "drv-1")));

        PublicTrackResponse r = service.track(token).orElseThrow();

        assertThat(r.status()).isEqualTo("RIDE_STARTED");
        assertThat(r.driverFirstName()).isEqualTo("Ravi");
        assertThat(r.vehicleNumber()).isEqualTo("KA01AB1234");
        assertThat(r.heading()).isEqualTo(45.0);
        assertThat(r.locationUpdatedAt()).isEqualTo(NOW.minusSeconds(4));
        assertThat(r.pickup().label()).isEqualTo("MG Road");
        assertThat(r.drop().lat()).isEqualTo(13.07);
        // ~11.1 km to the drop at 25 km/h
        assertThat(r.etaMinutes()).isBetween(26, 28);
        verify(location, never()).getDriverPosition(any(), any());
        assertThat(r.toString()).doesNotContain("4321").doesNotContain("cust-1");
    }

    @Test
    void track_beforePickup_etaIsToThePickup_andFallsBackToLocationsPing() {
        String token = tokenOf(service.create(RIDE_ID, CUSTOMER));
        ride.setStatus(RideStatus.DRIVER_ARRIVING);
        when(location.getDriverPosition("drv-1", TENANT)).thenReturn(Optional.of(
                new DriverPosition("drv-1", 12.97, 77.59, NOW.toEpochMilli())));

        PublicTrackResponse r = service.track(token).orElseThrow();

        assertThat(r.etaMinutes()).isZero();
        assertThat(r.heading()).isNull();
        assertThat(r.vehicleType()).isEqualTo("CAB_ECONOMY");
    }

    @Test
    void track_locationDown_answersWithoutAPosition() {
        String token = tokenOf(service.create(RIDE_ID, CUSTOMER));
        when(location.getDriverPosition("drv-1", TENANT)).thenThrow(new DownstreamUnavailableException("location",
                DownstreamUnavailableException.Reason.FAILED, null));

        PublicTrackResponse r = service.track(token).orElseThrow();

        assertThat(r.lat()).isNull();
        assertThat(r.etaMinutes()).isNull();
    }

    @Test
    void track_unknownBlankOrMissingToken_isEmpty() {
        service.create(RIDE_ID, CUSTOMER);

        assertThat(service.track("not-a-real-token")).isEmpty();
        assertThat(service.track(" ")).isEmpty();
        assertThat(service.track(null)).isEmpty();
    }

    @Test
    void track_afterTheHardCap_isEmpty() {
        String token = tokenOf(service.create(RIDE_ID, CUSTOMER));
        clock.set(NOW.plus(Duration.ofHours(6)));

        assertThat(service.track(token)).isEmpty();
    }

    @Test
    void track_endedRide_answersEndedDuringTheGrace_thenNothing() {
        String token = tokenOf(service.create(RIDE_ID, CUSTOMER));
        ride.setStatus(RideStatus.PAYMENT_PENDING);
        clock.set(NOW.plus(Duration.ofHours(1)));

        assertThat(service.track(token)).contains(PublicTrackResponse.ended("ENDED"));
        assertThat(links.rows.values().iterator().next().getExpiresAt())
                .isEqualTo(NOW.plus(Duration.ofHours(1)).plus(Duration.ofMinutes(10)));

        clock.set(NOW.plus(Duration.ofHours(1)).plus(Duration.ofMinutes(9)));
        assertThat(service.track(token)).contains(PublicTrackResponse.ended("ENDED"));
        clock.set(NOW.plus(Duration.ofHours(1)).plus(Duration.ofMinutes(10)));
        assertThat(service.track(token)).isEmpty();
    }

    @Test
    void track_endedWithNoGrace_isEmptyAtOnce() {
        configured("https://ride.example.com", 6, 0);
        String token = tokenOf(service.create(RIDE_ID, CUSTOMER));
        ride.setStatus(RideStatus.CANCELLED);

        assertThat(service.track(token)).isEmpty();
    }

    @Test
    void track_neverCrossesOrganizations_theRideMustBeInTheLinksOrganization() {
        String token = tokenOf(service.create(RIDE_ID, CUSTOMER));
        ride.setTenantId("org-b");

        assertThat(service.track(token)).isEmpty();

        when(rides.findByIdIgnoringTenant(RIDE_ID)).thenReturn(Optional.empty());
        assertThat(service.track(token)).isEmpty();
    }

    @Test
    void activeLinks_ofAnotherOrganization_areNotJoined() {
        service.create(RIDE_ID, CUSTOMER);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("cust-9", "CUSTOMER", "org-b"), null, List.of()));

        assertThat(links.findActiveForRide(RIDE_ID, NOW)).isEmpty();
    }

    @Test
    void track_setsTheLinksOrganizationForDownstreamCalls_andRestoresTheCallersAfterwards() {
        String token = tokenOf(service.create(RIDE_ID, CUSTOMER));
        org.slf4j.MDC.put("tenantId", "caller-org");
        when(drivers.find("drv-1", TENANT)).thenAnswer(inv -> {
            assertThat(org.slf4j.MDC.get("tenantId")).isEqualTo(TENANT);
            return Optional.empty();
        });

        service.track(token);

        assertThat(org.slf4j.MDC.get("tenantId")).isEqualTo("caller-org");
        org.slf4j.MDC.remove("tenantId");
    }

    @Test
    void track_withAnotherOrganizationsSignIn_readsTheLinkedRideUnscoped() {
        String token = tokenOf(service.create(RIDE_ID, CUSTOMER));
        // a viewer signed in to org-b: the scoped lookup would hide org-a's ride
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("someone", "CUSTOMER", "org-b"), null, List.of()));
        when(rides.findById(RIDE_ID)).thenReturn(Optional.empty());

        PublicTrackResponse r = service.track(token).orElseThrow();

        assertThat(r.status()).isEqualTo("RIDE_STARTED");
        verify(rides, never()).findById(any());
    }

    @Test
    void track_rideBackToSearchAfterADecline_keepsTheLinkLivePastTheGrace_andShowsTheNextDriver() {
        String token = tokenOf(service.create(RIDE_ID, CUSTOMER));
        ShareLinkEndListener listener = new ShareLinkEndListener(links, rides, service, clock);
        when(rides.findById(RIDE_ID)).thenReturn(Optional.of(ride));

        // assigned, then the driver declines: back to SEARCHING
        ride.setStatus(RideStatus.SEARCHING);
        listener.onLifecycleEvent(RideLifecycleEvent.builder().rideId(RIDE_ID).toStatus("SEARCHING").build());
        clock.set(NOW.plus(Duration.ofMinutes(5)));
        PublicTrackResponse between = service.track(token).orElseThrow();
        assertThat(between.status()).isEqualTo("SEARCHING");
        assertThat(between.driverFirstName()).isNull();
        assertThat(between.lat()).isNull();
        assertThat(between.pickup().label()).isEqualTo("MG Road");

        // reassigned to another driver, well past the 10-minute ended grace
        ride.setStatus(RideStatus.DRIVER_ASSIGNED);
        ride.setDriverId("drv-2");
        listener.onLifecycleEvent(RideLifecycleEvent.builder().rideId(RIDE_ID).toStatus("DRIVER_ASSIGNED").build());
        clock.set(NOW.plus(Duration.ofMinutes(30)));
        when(drivers.find("drv-2", TENANT)).thenReturn(Optional.of(
                new ShareDriverInfo("Anil", null, "Dzire", "KA02", "CAB_ECONOMY")));

        PublicTrackResponse live = service.track(token).orElseThrow();
        assertThat(live.status()).isEqualTo("DRIVER_ASSIGNED");
        assertThat(live.driverFirstName()).isEqualTo("Anil");
        assertThat(links.rows.values()).allMatch(l -> l.getEndedAt() == null);
    }

    @Test
    void track_endedRide_whoseLinksAreEndedConcurrently_answersEndedNot409() {
        RideShareLinkRepository racing = mock(RideShareLinkRepository.class);
        RideShareLinkEntity link = RideShareLinkEntity.builder().id("l1").tenantId(TENANT).rideId(RIDE_ID)
                .tokenHash(ShareTokens.hash("tok")).createdAt(NOW).expiresAt(NOW.plus(Duration.ofHours(6))).build();
        when(racing.findByTokenHash(ShareTokens.hash("tok"))).thenReturn(Optional.of(link));
        when(racing.markEnded(any(), any(), any())).thenThrow(
                new org.springframework.orm.ObjectOptimisticLockingFailureException(RideShareLinkEntity.class, "l1"));
        RideShareLinkService raced = new RideShareLinkService(rideService, rides, racing, settings, logger,
                lastLocation, location, drivers, clock, new ShareLinkProperties(null));
        ride.setStatus(RideStatus.RIDE_COMPLETED);

        assertThat(raced.track("tok")).contains(PublicTrackResponse.ended("ENDED"));
    }

    @Test
    void track_ignoresAPreviousDriversCachedPosition_andAsksLocationForTheCurrentDriver() {
        String token = tokenOf(service.create(RIDE_ID, CUSTOMER));
        ride.setDriverId("drv-2");
        when(location.getDriverPosition("drv-2", TENANT)).thenReturn(Optional.of(
                new DriverPosition("drv-2", 13.0, 77.6, NOW.toEpochMilli())));

        PublicTrackResponse r = service.track(token).orElseThrow();

        verify(lastLocation).find(RIDE_ID, "drv-2");
        assertThat(r.lat()).isEqualTo(13.0);
    }

    @Test
    void tokens_areRandom_andHashedDeterministically() {
        String a = ShareTokens.newToken();
        String b = ShareTokens.newToken();

        assertThat(a).isNotEqualTo(b).hasSize(43);
        assertThat(ShareTokens.hash(a)).hasSize(64).isEqualTo(ShareTokens.hash(a)).isNotEqualTo(ShareTokens.hash(b));
    }
}
