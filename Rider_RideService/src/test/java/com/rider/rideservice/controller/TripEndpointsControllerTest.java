package com.rider.rideservice.controller;

import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.service.DriverTripService;
import com.rider.rideservice.service.EarlyDropService;
import com.rider.rideservice.service.RideAssignmentService;
import com.rider.rideservice.service.RideCreationService;
import com.rider.rideservice.service.RideService;
import com.rider.rideservice.share.controller.PublicTrackController;
import com.rider.rideservice.share.controller.RideShareLinkController;
import com.rider.rideservice.share.dto.PublicTrackResponse;
import com.rider.rideservice.share.dto.ShareLinkResponse;
import com.rider.rideservice.share.service.RideShareLinkService;
import com.rider.rideservice.shared.exception.GlobalExceptionHandler;
import com.rider.rideservice.shared.exception.RideErrorCodes;
import com.rider.rideservice.shared.exception.RideRuleException;
import com.rider.rideservice.trip.LocationOverrideReason;
import com.rider.rideservice.trip.dto.EarlyDropRequest;
import com.rider.rideservice.trip.dto.LocationFixRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** HTTP shape of the section-7 endpoints: optional fix body, error envelope with errorCode and distances, bare bodies. */
class TripEndpointsControllerTest {

    private static final AuthPrincipal DRIVER = new AuthPrincipal("drv-1", "DRIVER", "org-a");
    private static final String BASE = "/api/v1/ride/rides/r1";

    private DriverTripService trips;
    private EarlyDropService earlyDrops;
    private RideShareLinkService shareLinks;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        trips = mock(DriverTripService.class);
        earlyDrops = mock(EarlyDropService.class);
        shareLinks = mock(RideShareLinkService.class);
        mvc = MockMvcBuilders.standaloneSetup(
                        new RideController(mock(RideService.class), mock(RideCreationService.class),
                                mock(RideAssignmentService.class), trips, mock(com.rider.rideservice.service.DirectCollectionService.class)),
                        new EarlyDropController(earlyDrops),
                        new RideShareLinkController(shareLinks),
                        new PublicTrackController(shareLinks))
                // the service's own ObjectMapper (fails on unknown fields unless a DTO opts out)
                .setMessageConverters(new org.springframework.http.converter.json.MappingJackson2HttpMessageConverter(
                        new com.rider.rideservice.config.AppConfig().objectMapper(
                                com.rider.rideservice.time.RideTimeProperties.defaults())))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(DRIVER, null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static RideRequestEntity ride(RideStatus status) {
        return RideRequestEntity.builder().id("r1").customerId("c1").driverId("drv-1").status(status)
                .paymentMethod("Cash").earlyDropExpiresAt(Instant.parse("2026-11-04T10:01:00Z")).build();
    }

    @Test
    void driverSteps_acceptNoBodyAtAll_likeOlderApps() throws Exception {
        when(trips.driverArriving("r1", DRIVER, null)).thenReturn(ride(RideStatus.DRIVER_ARRIVING));
        when(trips.driverArrived("r1", DRIVER, null)).thenReturn(ride(RideStatus.DRIVER_AT_PICKUP));
        when(trips.startRide("r1", "1234", DRIVER, null)).thenReturn(ride(RideStatus.RIDE_STARTED));
        when(trips.completeRide("r1", new BigDecimal("50"), DRIVER, null)).thenReturn(ride(RideStatus.PAYMENT_PENDING));

        mvc.perform(post(BASE + "/driver-arriving")).andExpect(status().isOk())
                .andExpect(jsonPath("$.object.status").value("DRIVER_ARRIVING"));
        mvc.perform(post(BASE + "/driver-arrived")).andExpect(status().isOk());
        mvc.perform(post(BASE + "/start").param("otp", "1234")).andExpect(status().isOk());
        mvc.perform(post(BASE + "/complete").param("finalFare", "50")).andExpect(status().isOk())
                .andExpect(jsonPath("$.object.paymentMethod").value("CASH"));
    }

    @Test
    void driverSteps_passTheFixBody_andIgnoreUnknownFields() throws Exception {
        when(trips.driverArrived(eq("r1"), eq(DRIVER), any())).thenReturn(ride(RideStatus.DRIVER_AT_PICKUP));

        mvc.perform(post(BASE + "/driver-arrived").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lat\":12.5,\"lng\":77.5,\"accuracyMeters\":7,\"capturedAt\":\"2026-11-04T10:00:00Z\","
                                + "\"overrideReason\":\"GPS_UNAVAILABLE\",\"overrideNote\":\"x\",\"speed\":3}"))
                .andExpect(status().isOk());

        ArgumentCaptor<LocationFixRequest> fix = ArgumentCaptor.forClass(LocationFixRequest.class);
        verify(trips).driverArrived(eq("r1"), eq(DRIVER), fix.capture());
        assertThat(fix.getValue()).isEqualTo(new LocationFixRequest(12.5, 77.5, 7.0, "2026-11-04T10:00:00Z",
                LocationOverrideReason.GPS_UNAVAILABLE, "x"));
    }

    @Test
    void anOutOfRangeLatitude_is400() throws Exception {
        mvc.perform(post(BASE + "/driver-arrived").contentType(MediaType.APPLICATION_JSON).content("{\"lat\":95,\"lng\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void ruleRefusals_useTheEnvelope_withErrorCodeAndDistances() throws Exception {
        when(trips.driverArrived(eq("r1"), eq(DRIVER), isNull())).thenThrow(new RideRuleException(
                HttpStatus.UNPROCESSABLE_ENTITY, RideErrorCodes.RIDE_NOT_AT_PICKUP, "too far", 812, 500));
        when(trips.completeRide(eq("r1"), isNull(), eq(DRIVER), isNull())).thenThrow(new RideRuleException(
                HttpStatus.FORBIDDEN, RideErrorCodes.RIDE_NOT_ASSIGNED_DRIVER, "not yours"));

        mvc.perform(post(BASE + "/driver-arrived"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(false))
                .andExpect(jsonPath("$.errorCode").value("RIDE_NOT_AT_PICKUP"))
                .andExpect(jsonPath("$.distanceMeters").value(812))
                .andExpect(jsonPath("$.radiusMeters").value(500));
        mvc.perform(post(BASE + "/complete"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("RIDE_NOT_ASSIGNED_DRIVER"))
                .andExpect(jsonPath("$.distanceMeters").doesNotExist());
    }

    @Test
    void earlyDrop_endpoints_answerTheBareRideResponse() throws Exception {
        when(earlyDrops.request(eq("r1"), eq(DRIVER), any())).thenReturn(ride(RideStatus.EARLY_DROP_REQUESTED));
        when(earlyDrops.accept("r1", DRIVER)).thenReturn(ride(RideStatus.PAYMENT_PENDING));
        when(earlyDrops.decline("r1", DRIVER)).thenThrow(RideRuleException.invalidState("already answered"));

        mvc.perform(post(BASE + "/early-drop").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lat\":1,\"lng\":2,\"reason\":\"rider asked\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EARLY_DROP_REQUESTED"))
                .andExpect(jsonPath("$.earlyDropExpiresAt").value("2026-11-04T10:01:00Z"))
                .andExpect(jsonPath("$.paymentMethod").value("CASH"));
        mvc.perform(post(BASE + "/early-drop/accept")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAYMENT_PENDING"));
        mvc.perform(post(BASE + "/early-drop/decline")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("RIDE_INVALID_STATE"));

        ArgumentCaptor<EarlyDropRequest> body = ArgumentCaptor.forClass(EarlyDropRequest.class);
        verify(earlyDrops).request(eq("r1"), eq(DRIVER), body.capture());
        assertThat(body.getValue().reason()).isEqualTo("rider asked");
        assertThat(body.getValue().fix().lat()).isEqualTo(1.0);
    }

    @Test
    void shareLinks_createAnswersUrlAndExpiry_deleteIs204_notConfiguredIs503() throws Exception {
        when(shareLinks.create("r1", DRIVER)).thenReturn(new ShareLinkResponse("https://x/track#tok",
                Instant.parse("2026-11-04T16:00:00Z")));

        mvc.perform(post(BASE + "/share-links")).andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("https://x/track#tok"))
                .andExpect(jsonPath("$.expiresAt").value("2026-11-04T16:00:00Z"));
        mvc.perform(delete(BASE + "/share-links")).andExpect(status().isNoContent());
        verify(shareLinks).revoke("r1", DRIVER);

        when(shareLinks.create("r1", DRIVER)).thenThrow(new RideRuleException(HttpStatus.SERVICE_UNAVAILABLE,
                RideErrorCodes.RIDE_SHARE_NOT_CONFIGURED, "off"));
        mvc.perform(post(BASE + "/share-links")).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errorCode").value("RIDE_SHARE_NOT_CONFIGURED"));
    }

    @Test
    void publicTrack_isPlainJson_neverCached_andAnUnknownTokenIsABare404() throws Exception {
        when(shareLinks.track("good")).thenReturn(Optional.of(PublicTrackResponse.ended("ENDED")));
        when(shareLinks.track("bad")).thenReturn(Optional.empty());

        mvc.perform(get("/api/v1/ride/public/track").header("X-Share-Token", "good"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Robots-Tag", "noindex, nofollow"))
                .andExpect(content().json("{\"status\":\"ENDED\"}", true));
        mvc.perform(get("/api/v1/ride/public/track").header("X-Share-Token", "bad"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().string(""));
        mvc.perform(get("/api/v1/ride/public/track")).andExpect(status().isNotFound());
        verify(shareLinks).track(null);
    }
}
