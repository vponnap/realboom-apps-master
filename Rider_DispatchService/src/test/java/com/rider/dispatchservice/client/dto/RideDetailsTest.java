package com.rider.dispatchservice.client.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.dispatchservice.shared.money.Money;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** The Ride service's estimated fare is read as {code, value}, and exactly from the legacy bare number of an older build. */
class RideDetailsTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void readsTheFareObject() throws Exception {
        RideDetails ride = mapper.readValue("{\"estimatedFare\":{\"code\":\"INR\",\"value\":245.5}}", RideDetails.class);
        assertThat(ride.getEstimatedFare()).isEqualTo(new Money("INR", new BigDecimal("245.50")));
    }

    @Test
    void readsTheLegacyNumberExactlyInTheDefaultCurrency() throws Exception {
        RideDetails ride = mapper.readValue("{\"estimatedFare\":0.1}", RideDetails.class);
        assertThat(ride.getEstimatedFare().value()).isEqualByComparingTo(new BigDecimal("0.1"));
        assertThat(ride.getEstimatedFare().code()).isEqualTo("INR");

        ride = mapper.readValue("{\"estimatedFare\":245}", RideDetails.class);
        assertThat(ride.getEstimatedFare().value()).isEqualByComparingTo("245.00");
    }

    @Test
    void anAbsentFareStaysNull() throws Exception {
        assertThat(mapper.readValue("{\"id\":\"r1\"}", RideDetails.class).getEstimatedFare()).isNull();
        assertThat(mapper.readValue("{\"estimatedFare\":null}", RideDetails.class).getEstimatedFare()).isNull();
    }
}
