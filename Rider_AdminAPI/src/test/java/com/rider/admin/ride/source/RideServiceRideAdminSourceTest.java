package com.rider.admin.ride.source;



import com.rider.admin.shared.money.Money;
import java.math.BigDecimal;
import com.rider.admin.integration.ride.RideServiceClient;
import com.rider.admin.ride.dto.BookingRideView;
import com.rider.admin.shared.dto.PageResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Postgres-mode ride source: a straight pass-through to RideService, with the caller id forwarded. */
class RideServiceRideAdminSourceTest {

    private final RideServiceClient client = mock(RideServiceClient.class);
    private final RideServiceRideAdminSource source = new RideServiceRideAdminSource(client);

    @Test
    void findAllTranslatesFiltersToRideServiceParameterNames() {
        PageResponse<BookingRideView> page = new PageResponse<>();
        when(client.findAll(anyMap())).thenReturn(page);
        Instant from = Instant.parse("2026-06-01T00:00:00Z");

        assertThat(source.findAll("d", "u", "completed", "AUTO", from, null, 2, 15)).isSameAs(page);

        @SuppressWarnings("unchecked") ArgumentCaptor<Map<String, Object>> params = ArgumentCaptor.forClass(Map.class);
        verify(client).findAll(params.capture());
        assertThat(params.getValue()).containsEntry("driverId", "d").containsEntry("customerId", "u").containsEntry("status", "completed")
                .containsEntry("vehicleType", "AUTO").containsEntry("from", from).containsEntry("page", 2).containsEntry("size", 15);
    }

    @Test
    void everyActionIsForwardedWithTheAdminUserId() {
        BookingRideView view = BookingRideView.builder().build();
        when(client.findById("r")).thenReturn(view);
        when(client.overrideFare("r", Money.of(new BigDecimal("10.0"), "INR"), "why", "a")).thenReturn(view);
        when(client.overrideCancellationFee("r", Money.of(new BigDecimal("3.0"), "INR"), "why", "a")).thenReturn(view);
        when(client.forceComplete("r", Money.of(new BigDecimal("8.0"), "INR"), "why", "a")).thenReturn(view);
        when(client.reassign("r", "d2", "why", "a")).thenReturn(view);
        when(client.cancel("r", "why", "a")).thenReturn(view);

        assertThat(source.findById("r")).isSameAs(view);
        assertThat(source.overrideFare("r", Money.of(new BigDecimal("10.0"), "INR"), "why", "a")).isSameAs(view);
        assertThat(source.overrideCancellationFee("r", Money.of(new BigDecimal("3.0"), "INR"), "why", "a")).isSameAs(view);
        assertThat(source.forceComplete("r", "why", Money.of(new BigDecimal("8.0"), "INR"), "a")).isSameAs(view);
        assertThat(source.reassign("r", "d2", "why", "a")).isSameAs(view);
        assertThat(source.cancel("r", "why", "a")).isSameAs(view);
    }
}
