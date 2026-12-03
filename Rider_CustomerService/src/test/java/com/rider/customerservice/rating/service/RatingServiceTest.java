package com.rider.customerservice.rating.service;

import com.rider.customerservice.rating.dto.DriverRatingSummaryResponse;
import com.rider.customerservice.rating.dto.SubmitRatingRequest;
import com.rider.customerservice.rating.repository.DriverRatingFeedbackRepository;
import com.rider.customerservice.shared.exception.CustomerServiceException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Focused unit test for the rating-summary average calculation, per the task's test requirements. */
class RatingServiceTest {

    private final DriverRatingFeedbackRepository repository = mock(DriverRatingFeedbackRepository.class);
    private final RatingService ratingService = new RatingService(repository);

    @Test
    void averageRatingIsComputedFromRepositoryAverage() {
        when(repository.averageRatingForDriver("driver-1")).thenReturn(4.5);
        when(repository.countByDriverId("driver-1")).thenReturn(8L);

        DriverRatingSummaryResponse summary = ratingService.getDriverRatingSummary("driver-1");

        assertThat(summary.driverId()).isEqualTo("driver-1");
        assertThat(summary.averageRating()).isEqualTo(4.5);
        assertThat(summary.ratingCount()).isEqualTo(8L);
    }

    @Test
    void averageRatingDefaultsToZeroWhenDriverHasNoRatings() {
        when(repository.averageRatingForDriver("driver-none")).thenReturn(null);
        when(repository.countByDriverId("driver-none")).thenReturn(0L);

        DriverRatingSummaryResponse summary = ratingService.getDriverRatingSummary("driver-none");

        assertThat(summary.averageRating()).isEqualTo(0.0);
        assertThat(summary.ratingCount()).isEqualTo(0L);
    }

    @Test
    void submitRatingRejectsNonCustomerRaters() {
        SubmitRatingRequest request = new SubmitRatingRequest(
                "driver-1", SubmitRatingRequest.RaterRole.DRIVER, "customer-1", 5, "great");

        assertThatThrownBy(() -> ratingService.submitRating("ride-1", request))
                .isInstanceOf(CustomerServiceException.class);
    }
}
