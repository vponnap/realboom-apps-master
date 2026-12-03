package com.rider.customerservice.rating.dto;

import com.rider.customerservice.rating.RatingConstants;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Body for POST /rides/{rideId}/rating.
 *
 * Field choices (documented per the task's "adapt sensibly" instruction): the monolith's
 * `user_feedbacks` table (ported as DriverRatingFeedbackEntity) is shaped strictly as
 * customer-rates-driver — columns are driver_id/customer_id/rating/comment, with no
 * "rater role" concept at all. Rather than widen the schema speculatively for a
 * driver-rates-customer flow nothing in the monolith ever implemented, this DTO keeps the
 * generic rater/ratee shape the task asked for but RatingService validates raterRole ==
 * CUSTOMER and rejects DRIVER-authored ratings with 400 (see RatingService#submitRating) -
 * i.e. raterId is stored as customerId, rateeId is stored as driverId. If/when
 * driver-rates-customer is needed, it should get its own table rather than overloading
 * this one.
 */
public record SubmitRatingRequest(
        @NotBlank String raterId,
        @NotNull RaterRole raterRole,
        @NotBlank String rateeId,
        @NotNull @Min(RatingConstants.MIN_RATING) @Max(RatingConstants.MAX_RATING) Integer rating,
        String comment
) {
    public enum RaterRole { CUSTOMER, DRIVER }
}
