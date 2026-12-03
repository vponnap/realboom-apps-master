package com.rider.customerservice.rating.customerrating.adapter.out;

import com.rider.customerservice.rating.customerrating.domain.CustomerRating;
import com.rider.customerservice.rating.customerrating.domain.CustomerRatingRepository;
import com.rider.customerservice.rating.customerrating.domain.DuplicateCustomerRatingException;
import com.rider.customerservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** JPA adapter for {@link CustomerRatingRepository}; reads are limited to the caller's organization. */
@Repository
@RequiredArgsConstructor
public class CustomerRatingRepositoryAdapter implements CustomerRatingRepository {

    private final JpaCustomerRatingByDriverRepository jpa;

    @Override
    public CustomerRating save(CustomerRating rating) {
        try {
            return toDomain(jpa.saveAndFlush(new CustomerRatingByDriverEntity(rating.id(), rating.tenantId(),
                    rating.rideId(), rating.customerId(), rating.driverId(), rating.rating(), rating.comment(),
                    rating.createdAt())));
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateCustomerRatingException(rating.rideId());
        }
    }

    @Override
    public boolean existsForRide(String rideId) {
        return jpa.existsByRideId(rideId);
    }

    @Override
    public Optional<CustomerRating> findByRideId(String rideId) {
        return jpa.findByRideId(rideId)
                .filter(row -> TenantAccess.canSee(row.getTenantId()))
                .map(CustomerRatingRepositoryAdapter::toDomain);
    }

    private static CustomerRating toDomain(CustomerRatingByDriverEntity row) {
        return new CustomerRating(row.getId(), row.getTenantId(), row.getRideId(), row.getCustomerId(),
                row.getDriverId(), row.getRating(), row.getComment(), row.getCreatedAt());
    }
}
