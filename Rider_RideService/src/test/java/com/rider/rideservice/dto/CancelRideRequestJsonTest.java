package com.rider.rideservice.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The cancel body takes the reason under either name (booking UX 9.8). */
class CancelRideRequestJsonTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void readsTheReasonFromCancellationReason() throws Exception {
        CancelRideRequest request = mapper.readValue(
                "{\"cancellationReason\":\"WAIT_TOO_LONG\",\"cancelledBy\":\"CUSTOMER\"}", CancelRideRequest.class);

        assertThat(request.reason()).isEqualTo("WAIT_TOO_LONG");
        assertThat(request.cancelledBy()).isEqualTo("CUSTOMER");
    }

    @Test
    void stillReadsTheLegacyReasonField() throws Exception {
        CancelRideRequest request = mapper.readValue("{\"reason\":\"Changed my plans\"}", CancelRideRequest.class);

        assertThat(request.reason()).isEqualTo("Changed my plans");
        assertThat(request.cancelledBy()).isNull();
    }

    @Test
    void noReasonIsNull() throws Exception {
        assertThat(mapper.readValue("{\"cancelledBy\":\"CUSTOMER\"}", CancelRideRequest.class).reason()).isNull();
    }
}
