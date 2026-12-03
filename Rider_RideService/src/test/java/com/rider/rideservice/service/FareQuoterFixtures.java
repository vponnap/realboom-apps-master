package com.rider.rideservice.service;

import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.PricingServiceClient;

import static org.mockito.Mockito.mock;

/** Test helpers for {@link RideFareQuoter}. */
final class FareQuoterFixtures {

    private FareQuoterFixtures() {
    }

    /** A real quoter over mocked clients: no route (empty) and no estimate (null), so every quote is empty. */
    static RideFareQuoter noQuote() {
        return new RideFareQuoter(mock(LocationServiceClient.class), mock(PricingServiceClient.class));
    }
}
