package com.rider.customerservice.rating.customerrating.application;

import com.rider.customerservice.rating.customerrating.domain.CustomerRating;
import com.rider.customerservice.rating.customerrating.domain.CustomerRatingConstants;
import com.rider.customerservice.rating.customerrating.domain.CustomerRatingRepository;
import com.rider.customerservice.rating.customerrating.domain.DuplicateCustomerRatingException;
import com.rider.customerservice.rating.customerrating.domain.RatedRide;
import com.rider.customerservice.rating.customerrating.domain.RideLookup;
import com.rider.customerservice.shared.exception.ConflictException;
import com.rider.customerservice.shared.exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.UUID;

/**
 * Use case: the driver of a finished ride rates its customer, once.
 * <p>
 * The ride is read from Rider_RideService first (no database transaction is open during that call): it must exist for
 * the caller, have the caller as its driver and be finished. The customer is taken from the ride, never from the
 * request. A second rating of the same ride is refused by a pre-check and, for a concurrent double submit, by the
 * unique constraint on the ride. A Ride outage surfaces as {@code DownstreamUnavailableException} (503), never as a
 * silent success.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CustomerRatingService {

    private final CustomerRatingRepository repository;
    private final RideLookup rideLookup;
    private final Clock clock;

    /**
     * @throws AccessDeniedException when the caller is not a driver, or not this ride's driver (403)
     * @throws NotFoundException     when Ride does not know the ride (404)
     * @throws ConflictException     when the ride is not finished or is already rated (409)
     * @throws com.railcab.resilient.DownstreamUnavailableException when Ride cannot answer (503)
     */
    public CustomerRatingView submit(SubmitCustomerRatingCommand command) {
        if (!command.callerIsDriver() || command.callerId() == null) {
            throw new AccessDeniedException(CustomerRatingConstants.MSG_NOT_A_DRIVER);
        }
        RatedRide ride = rideLookup.find(command.rideId(), command.callerCredential())
                .orElseThrow(() -> new NotFoundException(CustomerRatingConstants.MSG_RIDE_NOT_FOUND + command.rideId()));
        if (!command.callerId().equals(ride.driverId())) {
            throw new AccessDeniedException(CustomerRatingConstants.MSG_NOT_THE_RIDES_DRIVER);
        }
        if (!ride.isFinished()) {
            throw new ConflictException(CustomerRatingConstants.MSG_RIDE_NOT_FINISHED);
        }
        if (repository.existsForRide(command.rideId())) {
            throw new ConflictException(CustomerRatingConstants.MSG_ALREADY_RATED);
        }
        CustomerRating rating = new CustomerRating(UUID.randomUUID().toString(), command.tenantId(),
                command.rideId(), ride.customerId(), command.callerId(), command.rating(),
                blankToNull(command.comment()), clock.instant());
        try {
            CustomerRating saved = repository.save(rating);
            log.info("Driver {} rated customer {} for ride {}", saved.driverId(), saved.customerId(), saved.rideId());
            return toView(saved);
        } catch (DuplicateCustomerRatingException e) {
            throw new ConflictException(CustomerRatingConstants.MSG_ALREADY_RATED);
        }
    }

    private static String blankToNull(String comment) {
        return comment == null || comment.isBlank() ? null : comment.trim();
    }

    private static CustomerRatingView toView(CustomerRating rating) {
        return new CustomerRatingView(rating.id(), rating.rideId(), rating.customerId(), rating.driverId(),
                rating.rating(), rating.comment(), rating.createdAt());
    }
}
