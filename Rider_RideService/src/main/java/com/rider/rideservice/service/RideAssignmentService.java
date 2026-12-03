package com.rider.rideservice.service;


import com.rider.rideservice.shared.Money;
import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.PricingServiceClient;
import com.rider.rideservice.client.dto.LongPickupFeeRequest;
import com.rider.rideservice.client.dto.LongPickupFeeResponse;
import com.rider.rideservice.dto.AssignDriverRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Orchestrates Dispatch's assign-driver call. Deliberately NOT transactional, like {@link RideCreationService}: the
 * Pricing long-pickup fee call happens first, holding no database connection, and only then does
 * {@link RideService#assignDriver(String, String, BigDecimal)} open the short transaction that assigns the driver
 * and applies the fee.
 * <p>
 * Pricing is asked only for a new assignment that carries a pickup distance. Repeating the call for the driver who
 * already holds the ride asks nothing and changes nothing (the fee is never added twice); a different driver (after
 * a decline) replaces the previous driver's fee. A Pricing outage or error answer means no fee, logged.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RideAssignmentService {

    private final RideService rideService;
    private final PricingServiceClient pricingServiceClient;

    /**
     * @throws com.rider.rideservice.shared.exception.NotFoundException if the ride does not exist
     * @throws com.rider.rideservice.shared.exception.RideConflictException if the driver is on another active ride
     */
    public RideRequestEntity assign(String rideId, AssignDriverRequest request) {
        RideRequestEntity current = rideService.getRide(rideId);
        if (alreadyAssignedTo(current, request.driverId())) {
            return current;
        }
        BigDecimal fee = longPickupFee(current, request.pickupDistanceKm());
        return rideService.assignDriver(rideId, request.driverId(), fee);
    }

    private static boolean alreadyAssignedTo(RideRequestEntity ride, String driverId) {
        return Objects.equals(ride.getDriverId(), driverId)
                && (ride.getStatus() == RideStatus.DRIVER_ASSIGNED || ride.getStatus() == RideStatus.DRIVER_ACCEPTED);
    }

    /** The fee for this distance, or null when none applies, no distance was sent or Pricing could not answer. */
    private BigDecimal longPickupFee(RideRequestEntity ride, Double pickupDistanceKm) {
        if (pickupDistanceKm == null) {
            return null;
        }
        try {
            LongPickupFeeResponse answer = pricingServiceClient.longPickupFee(new LongPickupFeeRequest(
                    ride.getCityCode(),
                    ride.getVehicleType(),
                    pickupDistanceKm));
            return answer != null ? Money.valueOf(answer.fee()) : null;
        } catch (DownstreamUnavailableException e) {
            log.warn("No long-pickup fee for ride {} (Pricing unavailable: {})", ride.getId(), e.reason());
            return null;
        } catch (WebClientResponseException e) {
            // e.g. 404 while an older Pricing build without the endpoint is still deployed: never block the assignment
            log.warn("No long-pickup fee for ride {} (Pricing answered {})", ride.getId(), e.getStatusCode().value());
            return null;
        }
    }
}
