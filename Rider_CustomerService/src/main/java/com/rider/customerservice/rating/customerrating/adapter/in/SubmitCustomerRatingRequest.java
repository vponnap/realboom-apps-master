package com.rider.customerservice.rating.customerrating.adapter.in;

import com.rider.customerservice.rating.customerrating.domain.CustomerRatingConstants;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/customer/rides/{rideId}/customer-rating}. Who rates (the driver) and who is rated (the
 * ride's customer) never come from the body: the driver is the caller, the customer is read from the ride.
 */
public record SubmitCustomerRatingRequest(
        @NotNull @Min(CustomerRatingConstants.MIN_RATING) @Max(CustomerRatingConstants.MAX_RATING) Integer rating,
        @Size(max = CustomerRatingConstants.MAX_COMMENT_LENGTH) String comment
) {
}
