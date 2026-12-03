package com.rider.dispatchservice.dispatch.service;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.dispatchservice.client.LocationServiceClient;
import com.rider.dispatchservice.client.NmsServiceClient;
import com.rider.dispatchservice.client.RideServiceClient;
import com.rider.dispatchservice.client.dto.RideDetails;
import com.rider.dispatchservice.dispatch.dto.OfferBatchResponse;
import com.rider.dispatchservice.dispatch.dto.SearchDispatchRequest;
import com.rider.dispatchservice.dispatch.model.DispatchSearchEntity;
import com.rider.dispatchservice.dispatch.model.DispatchSearchStatus;
import com.rider.dispatchservice.dispatch.repository.DispatchSearchRepository;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.driver.repository.DriverRideRequestEventRepository;
import com.rider.dispatchservice.driver.service.DriverCacheService;
import com.rider.dispatchservice.shared.VehicleTypeCodes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A Location outage must leave the search pending and retryable, never end it as "no drivers". */
class DispatchServiceLocationOutageTest {

    private static final String RIDE_ID = "ride-1";

    private DispatchSearchRepository searchRepository;
    private DispatchService dispatchService;

    @BeforeEach
    void setUp() {
        RideServiceClient rideServiceClient = mock(RideServiceClient.class);
        LocationServiceClient locationServiceClient = mock(LocationServiceClient.class);
        searchRepository = mock(DispatchSearchRepository.class);
        DispatchSearchEntity search = DispatchSearchEntity.builder().rideId(RIDE_ID)
                .status(DispatchSearchStatus.ACTIVE).pickupLat(12.9).pickupLng(77.6)
                .vehicleType(VehicleTypeCodes.CAB_ECONOMY).startedAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now()).build();
        when(searchRepository.findById(RIDE_ID)).thenReturn(Optional.empty(), Optional.of(search));
        when(searchRepository.insertIfAbsent(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(1);
        when(searchRepository.claimRound(any(), anyInt(), any())).thenReturn(1);

        RideDetails ride = new RideDetails();
        ride.setId(RIDE_ID);
        ride.setStatus("SEARCHING");
        ride.setPickupLat(12.9);
        ride.setPickupLng(77.6);
        when(rideServiceClient.getRide(RIDE_ID)).thenReturn(ride);
        when(locationServiceClient.findNearbyDrivers(anyDouble(), anyDouble(), anyDouble(), any(), any()))
                .thenThrow(new DownstreamUnavailableException("location-service",
                        DownstreamUnavailableException.Reason.CIRCUIT_OPEN, null));

        dispatchService = new DispatchService(locationServiceClient, rideServiceClient,
                mock(NmsServiceClient.class), mock(DriverRepository.class), mock(DriverCacheService.class),
                mock(DriverRideRequestEventRepository.class), mock(DriverAcceptanceRateService.class),
                new DispatchSettings(new DispatchProperties()), mock(DispatchRanker.class), searchRepository, Clock.systemDefaultZone(),
                mock(DriverOfferPublisher.class),
                new org.springframework.transaction.support.TransactionTemplate(
                        mock(org.springframework.transaction.PlatformTransactionManager.class)),
                new RideCityResolver((com.railcab.configclient.city.CityLocator) null),
                new AirportQueueOrdering(new DispatchSettings(new DispatchProperties()), mock(QueueZoneDirectory.class)));
    }

    @Test
    void locationOutage_keepsSearchActiveAndGivesTheRoundBack() {
        OfferBatchResponse response = dispatchService.searchAndOffer(RIDE_ID, new SearchDispatchRequest());

        assertThat(response.getSearchStatus()).isEqualTo("ACTIVE");
        assertThat(response.getOfferedDriverIds()).isEmpty();
        // round 0 was claimed as round 1; the outage hands it back with a retry delay
        verify(searchRepository).deferRound(any(), org.mockito.ArgumentMatchers.eq(1), anyInt(), any(), any());
        verify(searchRepository, never()).close(any(), any(), any());
        verify(searchRepository, never()).recordProgress(any(), anyInt(), any(), any());
    }
}
