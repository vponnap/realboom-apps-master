package com.rider.customerservice.rating.customerrating.adapter.out;

import com.rider.customerservice.client.RideServiceClient;
import com.rider.customerservice.client.dto.RideDetailResponse;
import com.rider.customerservice.rating.customerrating.domain.RatedRide;
import com.rider.customerservice.rating.customerrating.domain.RideLookup;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** {@link RideLookup} over Rider_RideService's {@code GET /rides/{rideId}} ({@link RideServiceClient}). */
@Component
@RequiredArgsConstructor
public class RideServiceRideLookup implements RideLookup {

    private final RideServiceClient rideServiceClient;

    @Override
    public Optional<RatedRide> find(String rideId, String callerCredential) {
        return rideServiceClient.findRide(rideId, callerCredential)
                .map(RideServiceRideLookup::toRatedRide);
    }

    private static RatedRide toRatedRide(RideDetailResponse ride) {
        return new RatedRide(ride.id(), ride.customerId(), ride.driverId(), ride.status());
    }
}
