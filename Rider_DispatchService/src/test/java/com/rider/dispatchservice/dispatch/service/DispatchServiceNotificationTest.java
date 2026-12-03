package com.rider.dispatchservice.dispatch.service;

import com.rider.dispatchservice.client.LocationServiceClient;
import com.rider.dispatchservice.client.NmsServiceClient;
import com.rider.dispatchservice.client.RideServiceClient;
import com.rider.dispatchservice.client.dto.NearbyDriverLocation;
import com.rider.dispatchservice.client.dto.NotificationRequest;
import com.rider.dispatchservice.client.dto.RideDetails;
import com.rider.dispatchservice.dispatch.dto.OfferBatchResponse;
import com.rider.dispatchservice.dispatch.dto.SearchDispatchRequest;
import com.rider.dispatchservice.dispatch.model.DispatchSearchEntity;
import com.rider.dispatchservice.dispatch.model.DispatchSearchStatus;
import com.rider.dispatchservice.dispatch.repository.DispatchSearchRepository;
import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.driver.repository.DriverRideRequestEventRepository;
import com.rider.dispatchservice.driver.service.DriverCacheService;
import com.rider.dispatchservice.shared.VehicleTypeCodes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Focused tests for the NMS notification wiring added to DispatchService.searchAndOffer —
 * the "driver receives a new ride offer" HLD event. Mirrors the "unreachable dependency
 * doesn't fail the operation" style used elsewhere in this repo (e.g.
 * RideServiceDriverSummaryTest): proves (a) each offered driver gets exactly one notify()
 * call with the right event/recipient, and (b) an NMS failure never fails the search/offer
 * flow that triggered it.
 */
class DispatchServiceNotificationTest {

    private static final String RIDE_ID = "ride-1";
    private static final String DRIVER_ID = "drv-1";

    private RideServiceClient rideServiceClient;
    private LocationServiceClient locationServiceClient;
    private DriverRepository driverRepository;
    private DriverCacheService driverCacheService;
    private DriverRideRequestEventRepository eventRepository;
    private DispatchRanker dispatchRanker;
    private NmsServiceClient nmsServiceClient;
    private DispatchSearchRepository searchRepository;
    private DispatchService dispatchService;
    private DriverOfferPublisher offerPublisher;

    @BeforeEach
    void setUp() {
        rideServiceClient = mock(RideServiceClient.class);
        locationServiceClient = mock(LocationServiceClient.class);
        driverRepository = mock(DriverRepository.class);
        driverCacheService = mock(DriverCacheService.class);
        eventRepository = mock(DriverRideRequestEventRepository.class);
        DriverAcceptanceRateService acceptanceRateService = mock(DriverAcceptanceRateService.class);
        DispatchProperties dispatchProperties = new DispatchProperties();
        dispatchRanker = mock(DispatchRanker.class);
        nmsServiceClient = mock(NmsServiceClient.class);
        offerPublisher = mock(DriverOfferPublisher.class);
        searchRepository = mock(DispatchSearchRepository.class);
        DispatchSearchEntity search = DispatchSearchEntity.builder().rideId(RIDE_ID)
                .status(DispatchSearchStatus.ACTIVE).requestedRadiusKm(5.0).pickupLat(12.9).pickupLng(77.6)
                .vehicleType(VehicleTypeCodes.CAB_ECONOMY).startedAt(java.time.LocalDateTime.now())
                .updatedAt(java.time.LocalDateTime.now()).build();
        when(searchRepository.findById(RIDE_ID)).thenReturn(Optional.empty(), Optional.of(search));
        when(searchRepository.insertIfAbsent(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(1);
        when(searchRepository.claimRound(any(), org.mockito.ArgumentMatchers.anyInt(), any())).thenReturn(1);
        when(driverRepository.transitionStatus(any(), any(), any(), any())).thenReturn(1);

        RideDetails ride = new RideDetails();
        ride.setId(RIDE_ID);
        ride.setPickupLat(12.9);
        ride.setPickupLng(77.6);
        ride.setVehicleType(VehicleTypeCodes.CAB_ECONOMY);
        when(rideServiceClient.getRide(RIDE_ID)).thenReturn(ride);

        NearbyDriverLocation location = new NearbyDriverLocation();
        location.setDriverId(DRIVER_ID);
        location.setLatitude(12.91);
        location.setLongitude(77.61);
        location.setDistanceKm(1.2);
        when(locationServiceClient.findNearbyDrivers(anyDouble(), anyDouble(), anyDouble(), any(), any()))
                .thenReturn(List.of(location));

        when(driverCacheService.findAvailable(any())).thenReturn(java.util.Set.of(DRIVER_ID));
        when(driverCacheService.findAllById(any())).thenReturn(java.util.Map.of(DRIVER_ID,
                DriverEntity.builder().id(DRIVER_ID).name("Ravi Kumar").build()));
        when(driverRepository.findById(DRIVER_ID)).thenReturn(Optional.of(
                DriverEntity.builder().id(DRIVER_ID).name("Ravi Kumar").build()));

        // Neutral ranking (no acceptance-rate influence needed for this test).
        when(dispatchRanker.rank(any(), any(), any())).thenAnswer(call -> call.getArgument(0));

        dispatchService = new DispatchService(
                locationServiceClient,
                rideServiceClient,
                nmsServiceClient,
                driverRepository,
                driverCacheService,
                eventRepository,
                acceptanceRateService,
                new DispatchSettings(dispatchProperties),
                dispatchRanker,
                searchRepository,
                java.time.Clock.systemDefaultZone(),
                offerPublisher,
                transaction(),
                new RideCityResolver((com.railcab.configclient.city.CityLocator) null),
                new AirportQueueOrdering(new DispatchSettings(dispatchProperties), mock(QueueZoneDirectory.class))
        );
    }

    private static org.springframework.transaction.support.TransactionTemplate transaction() {
        return new org.springframework.transaction.support.TransactionTemplate(
                mock(org.springframework.transaction.PlatformTransactionManager.class));
    }

    private SearchDispatchRequest defaultSearchRequest() {
        SearchDispatchRequest request = new SearchDispatchRequest();
        request.setRadiusKm(5.0);
        return request;
    }

    @Test
    void searchAndOffer_notifiesEachOfferedDriver() {
        OfferBatchResponse response = dispatchService.searchAndOffer(RIDE_ID, defaultSearchRequest());

        assertFalse(response.getOfferedDriverIds().isEmpty());

        ArgumentCaptor<NotificationRequest> captor = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(nmsServiceClient).notify(captor.capture());
        NotificationRequest sent = captor.getValue();
        assertEquals("DRIVER_ASSIGNED", sent.getEvent());
        assertEquals(List.of(DRIVER_ID), sent.getUserIds());
        assertEquals(RIDE_ID, sent.getVariables().get("rideId"));
    }

    @Test
    void searchAndOffer_storesAnOnboardedVehicleTypeAsItsCodeAndAsksLocationForThatTypeOnly() {
        SearchDispatchRequest request = defaultSearchRequest();
        request.setVehicleType("Suv Xl");
        DispatchSearchEntity suvSearch = DispatchSearchEntity.builder().rideId(RIDE_ID)
                .status(DispatchSearchStatus.ACTIVE).requestedRadiusKm(5.0).pickupLat(12.9).pickupLng(77.6)
                .vehicleType("SUV_XL").startedAt(java.time.LocalDateTime.now())
                .updatedAt(java.time.LocalDateTime.now()).build();
        when(searchRepository.findById(RIDE_ID)).thenReturn(Optional.empty(), Optional.of(suvSearch));

        dispatchService.searchAndOffer(RIDE_ID, request);

        verify(searchRepository).insertIfAbsent(any(), any(), any(), any(), any(),
                org.mockito.ArgumentMatchers.eq("SUV_XL"), any(), any(), any(), any());
        verify(locationServiceClient).findNearbyDrivers(anyDouble(), anyDouble(), anyDouble(),
                org.mockito.ArgumentMatchers.eq("SUV_XL"), any());
        verify(locationServiceClient, org.mockito.Mockito.never()).findNearbyDrivers(anyDouble(), anyDouble(), anyDouble(),
                org.mockito.ArgumentMatchers.eq(VehicleTypeCodes.CAB_ECONOMY), any());
    }

    @Test
    void searchAndOffer_nmsUnavailable_stillReturnsOfferBatch() {
        doThrow(new RuntimeException("NMS service unreachable"))
                .when(nmsServiceClient).notify(any(NotificationRequest.class));

        OfferBatchResponse response = assertDoesNotThrow(
                () -> dispatchService.searchAndOffer(RIDE_ID, defaultSearchRequest()));

        assertFalse(response.getOfferedDriverIds().isEmpty());
        assertEquals(List.of(DRIVER_ID), response.getOfferedDriverIds());
    }

    @Test
    void searchAndOffer_pushesLiveOfferWithRideFromThisRound() {
        java.time.Instant before = java.time.Instant.now();
        dispatchService.searchAndOffer(RIDE_ID, defaultSearchRequest());

        ArgumentCaptor<RideDetails> ride = ArgumentCaptor.forClass(RideDetails.class);
        ArgumentCaptor<java.time.Instant> expiresAt = ArgumentCaptor.forClass(java.time.Instant.class);
        verify(offerPublisher).rideOffered(org.mockito.ArgumentMatchers.eq(RIDE_ID), ride.capture(),
                org.mockito.ArgumentMatchers.eq(DRIVER_ID), expiresAt.capture(), org.mockito.ArgumentMatchers.eq(20));
        assertEquals(VehicleTypeCodes.CAB_ECONOMY, ride.getValue().getVehicleType());
        // The default offer window is 20 seconds from the offer.
        assertFalse(expiresAt.getValue().isBefore(before.plusSeconds(19)));
        assertFalse(expiresAt.getValue().isAfter(java.time.Instant.now().plusSeconds(21)));
        verify(rideServiceClient, org.mockito.Mockito.times(1)).getRide(RIDE_ID);
    }

    @Test
    void searchAndOffer_offerPushCarriesTheOfferWindow() {
        dispatchService.searchAndOffer(RIDE_ID, defaultSearchRequest());

        ArgumentCaptor<NotificationRequest> captor = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(nmsServiceClient).notify(captor.capture());
        assertEquals("20", captor.getValue().getVariables().get("offerTtlSeconds"));
        java.time.Instant expiresAt =
                java.time.Instant.parse(String.valueOf(captor.getValue().getVariables().get("offerExpiresAt")));
        assertFalse(expiresAt.isBefore(java.time.Instant.now().plusSeconds(15)));
    }

    @Test
    void searchAndOffer_redisDown_stillReturnsOfferBatch() {
        org.springframework.data.redis.core.StringRedisTemplate redis =
                mock(org.springframework.data.redis.core.StringRedisTemplate.class);
        doThrow(new RuntimeException("redis down")).when(redis).convertAndSend(any(), any());
        dispatchService = new DispatchService(locationServiceClient, rideServiceClient, nmsServiceClient,
                driverRepository, driverCacheService, eventRepository, mock(DriverAcceptanceRateService.class),
                new DispatchSettings(new DispatchProperties()), dispatchRanker, searchRepository,
                java.time.Clock.systemDefaultZone(),
                new com.rider.dispatchservice.dispatch.relay.RedisDriverOfferPublisher(
                        redis, new com.fasterxml.jackson.databind.ObjectMapper()),
                transaction(),
                new RideCityResolver((com.railcab.configclient.city.CityLocator) null),
                new AirportQueueOrdering(new DispatchSettings(new DispatchProperties()), mock(QueueZoneDirectory.class)));

        OfferBatchResponse response = assertDoesNotThrow(
                () -> dispatchService.searchAndOffer(RIDE_ID, defaultSearchRequest()));

        assertEquals(List.of(DRIVER_ID), response.getOfferedDriverIds());
        verify(redis).convertAndSend(any(), any());
    }
}
