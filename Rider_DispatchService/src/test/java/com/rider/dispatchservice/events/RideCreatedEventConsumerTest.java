package com.rider.dispatchservice.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.configclient.city.CityLocator;
import com.railcab.configclient.city.CityLookup;
import com.railcab.configclient.city.GeoPoint;
import com.railcab.configclient.city.ServiceArea;
import com.railcab.resilient.TenantIdPropagation;
import com.rider.dispatchservice.dispatch.dto.SearchDispatchRequest;
import com.rider.dispatchservice.dispatch.service.DispatchService;
import com.rider.dispatchservice.dispatch.service.RideCityResolver;
import com.rider.dispatchservice.shared.VehicleTypeCodes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RideCreatedEventConsumerTest {

    private final DispatchService dispatchService = mock(DispatchService.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CityLocator cityLocator = mock(CityLocator.class);
    private final RideCreatedEventConsumer consumer = new RideCreatedEventConsumer(dispatchService, new ObjectMapper(),
            jdbc, new RideCityResolver(cityLocator));

    @BeforeEach
    void setUp() {
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);
    }

    private SearchDispatchRequest dispatched(String rideId) {
        ArgumentCaptor<SearchDispatchRequest> request = ArgumentCaptor.forClass(SearchDispatchRequest.class);
        verify(dispatchService).searchAndOffer(eq(rideId), request.capture());
        return request.getValue();
    }

    @Test
    void anEventWithACityCode_carriesItWithoutALookup() throws Exception {
        consumer.onRideCreated("{\"eventId\":\"e1\",\"rideId\":\"r1\",\"pickupLat\":17.4,\"pickupLng\":78.5,"
                + "\"vehicleType\":\"BIKE\",\"tenantId\":\" org-a \",\"cityCode\":\"hyd\"}");

        SearchDispatchRequest request = dispatched("r1");
        assertThat(request.getCityCode()).isEqualTo("HYD");
        assertThat(request.getTenantId()).isEqualTo("org-a");
        assertThat(request.getVehicleType()).isEqualTo(VehicleTypeCodes.BIKE);
        verify(cityLocator, never()).locate(anyDouble(), anyDouble(), any());
    }

    @Test
    void anEventWithoutACityCode_findsTheCityFromThePickupForTheRideOrganization() throws Exception {
        when(cityLocator.locate(17.4, 78.5, "org-a")).thenReturn(CityLookup.found(new ServiceArea("HYD", "Hyderabad",
                null, null, "LIVE", new GeoPoint(17.4, 78.5), 30.0, List.of(), "org-a")));

        consumer.onRideCreated("{\"eventId\":\"e2\",\"rideId\":\"r2\",\"pickupLat\":17.4,\"pickupLng\":78.5,"
                + "\"vehicleType\":\"BIKE\",\"tenantId\":\"org-a\",\"cityCode\":null}");

        assertThat(dispatched("r2").getCityCode()).isEqualTo("HYD");
    }

    @Test
    void anEventOutsideEveryCity_hasNoCity() throws Exception {
        when(cityLocator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.outside());

        consumer.onRideCreated("{\"rideId\":\"r3\",\"pickupLat\":1.0,\"pickupLng\":2.0,\"radiusKm\":7.5}");

        SearchDispatchRequest request = dispatched("r3");
        assertThat(request.getCityCode()).isNull();
        assertThat(request.getTenantId()).isNull();
        assertThat(request.getRadiusKm()).isEqualTo(7.5);
    }

    @Test
    void theRideOrganizationIsOnTheThreadOnlyWhileDispatching() throws Exception {
        doAnswer(call -> {
            assertThat(MDC.get(TenantIdPropagation.MDC_KEY)).isEqualTo("org-a");
            return null;
        }).when(dispatchService).searchAndOffer(eq("r4"), any());

        consumer.onRideCreated("{\"rideId\":\"r4\",\"tenantId\":\"org-a\",\"cityCode\":\"HYD\"}");

        assertThat(MDC.get(TenantIdPropagation.MDC_KEY)).isNull();
        assertThat(dispatched("r4").getPickupLat()).isNull();
    }

    @Test
    void aReplayedEventIsIgnored() throws Exception {
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(0);

        consumer.onRideCreated("{\"eventId\":\"e1\",\"rideId\":\"r1\",\"cityCode\":\"HYD\"}");

        verify(dispatchService, never()).searchAndOffer(any(), any());
    }

    @Test
    void anEventWithoutARideIdIsRejected() {
        assertThatThrownBy(() -> consumer.onRideCreated("{\"cityCode\":\"HYD\"}"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
