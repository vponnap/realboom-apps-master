package com.rider.locationservice.location.controller;

import com.rider.locationservice.location.dto.DriverLocationResponse;
import com.rider.locationservice.location.dto.LocationPingResponse;
import com.rider.locationservice.location.live.LiveDriversPage;
import com.rider.locationservice.location.live.LiveFleetService;
import com.rider.locationservice.location.service.DriverLocationService;
import com.rider.locationservice.location.service.NearbyDisplayRadiusService;
import com.rider.locationservice.maps.IMapsService;
import com.rider.locationservice.maps.dto.PlaceSuggestion;
import com.rider.locationservice.maps.dto.RouteResponse;
import com.rider.locationservice.shared.exception.GlobalExceptionHandler;
import com.rider.locationservice.shared.exception.LocationServiceException;
import com.rider.locationservice.shared.exception.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Controllers and the shared error envelope, wired standalone (no Spring context, no Redis). */
class LocationControllersTest {

    private DriverLocationService locations;
    private IMapsService maps;
    private LiveFleetService fleet;
    private NearbyDisplayRadiusService radius;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        locations = mock(DriverLocationService.class);
        maps = mock(IMapsService.class);
        fleet = mock(LiveFleetService.class);
        radius = mock(NearbyDisplayRadiusService.class);
        when(radius.radiusKm(anyDouble(), anyDouble(), any())).thenAnswer(inv -> inv.getArgument(2));
        mvc = MockMvcBuilders.standaloneSetup(new LocationController(locations, maps, fleet, radius),
                new InternalLocationController(maps, locations))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    void pingReturnsServiceResultInEnvelope() throws Exception {
        when(locations.ping(eq("d1"), any())).thenReturn(LocationPingResponse.builder().accepted(true).reason("x").build());

        mvc.perform(post("/api/v1/location/drivers/d1/ping").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":10.5,\"longitude\":20.5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.object.accepted").value(true));
    }

    @Test
    void pingWithOutOfRangeLatitudeIsRejectedWithFieldMessage() throws Exception {
        mvc.perform(post("/api/v1/location/drivers/d1/ping").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":95,\"longitude\":20.5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(false))
                .andExpect(jsonPath("$.errorMsg").value(org.hamcrest.Matchers.containsString("latitude")));
    }

    @Test
    void malformedBodyIsBadRequest() throws Exception {
        mvc.perform(post("/api/v1/location/drivers/d1/ping").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(false));
    }

    @Test
    void currentLocationReturnsDriverAndMissingIs404() throws Exception {
        when(locations.getCurrentLocation("d1")).thenReturn(DriverLocationResponse.builder().driverId("d1").latitude(1.0).build());
        when(locations.getCurrentLocation("ghost")).thenThrow(new NotFoundException("No known location for driver ghost"));

        mvc.perform(get("/api/v1/location/drivers/d1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.object.driverId").value("d1"));
        mvc.perform(get("/api/v1/location/drivers/ghost")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorMsg").value("No known location for driver ghost"));
    }

    @Test
    void removeDriverDelegates() throws Exception {
        mvc.perform(delete("/api/v1/location/drivers/d1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true));

        verify(locations).removeDriver("d1");
    }

    @Test
    void nearbyParsesCandidateIdsAndPassesLimit() throws Exception {
        when(locations.findNearby(anyDouble(), anyDouble(), any(), any(), any())).thenReturn(List.of());

        mvc.perform(get("/api/v1/location/drivers/nearby").param("lat", "1").param("lng", "2")
                        .param("radiusKm", "3").param("candidateDriverIds", " a, ,b ").param("limit", "5"))
                .andExpect(status().isOk());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Set<String>> ids = ArgumentCaptor.forClass(Set.class);
        verify(locations).findNearby(eq(1.0), eq(2.0), eq(3.0), ids.capture(), eq(5));
        assertThat(ids.getValue()).containsExactlyInAnyOrder("a", "b");
    }

    @Test
    void nearbyWithoutCandidatesPassesNull() throws Exception {
        mvc.perform(get("/api/v1/location/drivers/nearby").param("lat", "1").param("lng", "2")
                .param("candidateDriverIds", "  ")).andExpect(status().isOk());

        verify(locations).findNearby(1.0, 2.0, null, null, null);
    }

    @Test
    void nearbyWithoutRadius_usesTheCityDisplayRadius() throws Exception {
        when(radius.radiusKm(1.0, 2.0, null)).thenReturn(3.0);

        mvc.perform(get("/api/v1/location/drivers/nearby").param("lat", "1").param("lng", "2"))
                .andExpect(status().isOk());

        verify(locations).findNearby(1.0, 2.0, 3.0, null, null);
    }

    @Test
    void internalDriverPosition_returnsLatLngAndTimestampInTheEnvelope() throws Exception {
        when(locations.getCurrentLocation("d1")).thenReturn(DriverLocationResponse.builder()
                .driverId("d1").latitude(12.5).longitude(77.25).timestampMs(1234L).build());

        mvc.perform(get("/api/v1/internal/location/drivers/d1/position"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.object.driverId").value("d1"))
                .andExpect(jsonPath("$.object.lat").value(12.5))
                .andExpect(jsonPath("$.object.lng").value(77.25))
                .andExpect(jsonPath("$.object.timestampMs").value(1234))
                .andExpect(jsonPath("$.object.latitude").doesNotExist());
    }

    @Test
    void internalDriverPosition_unknownOrOtherOrganizationsDriverIs404() throws Exception {
        when(locations.getCurrentLocation("ghost")).thenThrow(new NotFoundException("No known location for driver ghost"));

        mvc.perform(get("/api/v1/internal/location/drivers/ghost/position"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(false));
    }

    @Test
    void internalNearby_neverUsesTheDisplayRadius() throws Exception {
        mvc.perform(get("/api/v1/internal/location/drivers/nearby").param("lat", "1").param("lng", "2"))
                .andExpect(status().isOk());

        verify(locations).findNearby(1.0, 2.0, null, null, null);
        org.mockito.Mockito.verifyNoInteractions(radius);
    }

    @Test
    void liveListsFleetAndInvalidParametersAre400() throws Exception {
        when(fleet.findLive(0, 10, 60)).thenReturn(new LiveDriversPage(List.of(), 0, 10, 0L, 60, 1L));
        when(fleet.findLive(0, 999, null)).thenThrow(new LocationServiceException("size must be between 1 and 100"));

        mvc.perform(get("/api/v1/location/drivers/live").param("page", "0").param("size", "10")
                .param("activeWithinSeconds", "60")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/location/drivers/live").param("page", "0").param("size", "999"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorMsg").value("size must be between 1 and 100"));
    }

    @Test
    void geocodeGetAndPostDelegateToMaps() throws Exception {
        when(maps.searchPlaces("char", 1.0, 2.0)).thenReturn(List.of(PlaceSuggestion.builder().name("Charminar").build()));
        when(maps.searchPlaces("char", null, null)).thenReturn(List.of());

        mvc.perform(get("/api/v1/location/geocode").param("query", "char").param("lat", "1").param("lng", "2"))
                .andExpect(jsonPath("$.object[0].name").value("Charminar"));
        mvc.perform(post("/api/v1/location/geocode").contentType(MediaType.APPLICATION_JSON).content("{\"query\":\"char\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/location/geocode").contentType(MediaType.APPLICATION_JSON).content("{\"query\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reverseGeocodeAndRouteDelegate() throws Exception {
        when(maps.reverseGeocode(1.0, 2.0)).thenReturn(PlaceSuggestion.builder().label("here").build());
        when(maps.route(1.0, 2.0, 3.0, 4.0)).thenReturn(RouteResponse.builder().distanceKm(9.0).build());

        mvc.perform(post("/api/v1/location/reverse-geocode").contentType(MediaType.APPLICATION_JSON)
                .content("{\"latitude\":1,\"longitude\":2}")).andExpect(jsonPath("$.object.label").value("here"));
        mvc.perform(post("/api/v1/location/route").contentType(MediaType.APPLICATION_JSON)
                .content("{\"pickupLat\":1,\"pickupLng\":2,\"dropLat\":3,\"dropLng\":4}"))
                .andExpect(jsonPath("$.object.distanceKm").value(9.0));
        mvc.perform(post("/api/v1/location/route").contentType(MediaType.APPLICATION_JSON).content("{\"pickupLat\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidRouteCoordinatesFromServiceAre400() throws Exception {
        when(maps.route(1.0, 2.0, 3.0, 400.0)).thenThrow(new LocationServiceException("drop coordinates are invalid"));

        mvc.perform(post("/api/v1/location/route").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pickupLat\":1,\"pickupLng\":2,\"dropLat\":3,\"dropLng\":400}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorMsg").value("drop coordinates are invalid"));
    }

    @Test
    void internalEndpointsDelegate() throws Exception {
        when(maps.routeSummary(1.0, 2.0, 3.0, 4.0)).thenReturn(RouteResponse.builder().distanceKm(2.0)
                .durationMinutes(5.0).geometry(java.util.List.of()).estimated(true).build());

        mvc.perform(post("/api/v1/internal/location/route").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pickupLat\":1,\"pickupLng\":2,\"dropLat\":3,\"dropLng\":4}"))
                .andExpect(jsonPath("$.object.distanceKm").value(2.0))
                .andExpect(jsonPath("$.object.durationMinutes").value(5.0))
                .andExpect(jsonPath("$.object.estimated").doesNotExist());
        verify(maps, org.mockito.Mockito.never()).route(any(), any(), any(), any());
        mvc.perform(get("/api/v1/internal/location/drivers/nearby").param("lat", "1").param("lng", "2")
                .param("limit", "3")).andExpect(status().isOk());

        verify(locations).findNearby(1.0, 2.0, null, null, 3);
    }

    // ── exception handler cases not reachable through the controllers ────

    @Test
    void handlerMapsSecurityAndUnexpectedErrors() {
        GlobalExceptionHandler h = new GlobalExceptionHandler();

        var unauth = h.handleAuthenticationException(new BadCredentialsException("x"));
        assertThat(unauth.getStatusCode().value()).isEqualTo(401);
        assertThat(unauth.getBody().isStatus()).isFalse();

        var denied = h.handleAccessDeniedException(new AccessDeniedException("nope"));
        assertThat(denied.getStatusCode().value()).isEqualTo(403);
        assertThat(denied.getBody().getErrorMsg()).isEqualTo("nope");

        var deniedDefault = h.handleAccessDeniedException(new AccessDeniedException(null));
        assertThat(deniedDefault.getBody().getErrorMsg()).isNotBlank();

        var boom = h.handleGenericException(new IllegalStateException("secret internals"));
        assertThat(boom.getStatusCode().value()).isEqualTo(500);
        assertThat(boom.getBody().getErrorMsg()).doesNotContain("secret internals");
    }
}
