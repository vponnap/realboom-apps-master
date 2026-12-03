package com.rider.customerservice.rating.service;

import com.rider.customerservice.rating.RatingConstants;
import com.rider.customerservice.rating.dto.DriverRatingSummaryResponse;
import com.rider.customerservice.rating.dto.RatingResponse;
import com.rider.customerservice.rating.dto.SubmitRatingRequest;
import com.rider.customerservice.rating.entity.DriverRatingFeedbackEntity;
import com.rider.customerservice.rating.repository.DriverRatingFeedbackRepository;
import com.rider.customerservice.security.TenantAccess;
import com.rider.customerservice.shared.exception.CustomerServiceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Rating/feedback domain logic. submitRating's validation (rating must be 1-5, ids
 * required) is ported from Rider_BookingsAPI's
 * CustomerController#submitFeedback(SubmitDriverFeedbackRequest) — see SubmitRatingRequest's
 * javadoc for the raterRole adaptation. averageRatingForDriver/summary is NEW logic (the
 * monolith never computed an average), covered by RatingServiceTest.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RatingService {

    private final DriverRatingFeedbackRepository ratingRepository;

    @Transactional
    public RatingResponse submitRating(String rideId, SubmitRatingRequest request) {
        if (request.raterRole() != SubmitRatingRequest.RaterRole.CUSTOMER) {
            // See SubmitRatingRequest javadoc: user_feedbacks is customer-rates-driver only.
            throw new CustomerServiceException(
                    "Only CUSTOMER-authored ratings are supported by this endpoint today");
        }
        // Ported validation from CustomerController#submitFeedback
        if (rideId == null || rideId.isBlank()) {
            throw new CustomerServiceException("rideId is required");
        }
        if (request.rating() < RatingConstants.MIN_RATING || request.rating() > RatingConstants.MAX_RATING) {
            throw new CustomerServiceException("rating must be between 1 and 5");
        }

        DriverRatingFeedbackEntity feedback = DriverRatingFeedbackEntity.builder()
                .id(UUID.randomUUID().toString())
                .customerId(request.raterId())
                .driverId(request.rateeId())
                .tenantId(TenantAccess.stamp())
                .rideId(rideId)
                .rating(request.rating())
                .comment(request.comment())
                .createdAt(LocalDateTime.now())
                .build();

        return toResponse(ratingRepository.save(feedback));
    }

    /**
     * NEW: average + count for a driver. This is the endpoint Rider_DispatchService would
     * call to feed its acceptance-rate-weighted ranking (assumed future integration — no
     * Dispatch-side caller is implemented here, see task scope).
     */
    public DriverRatingSummaryResponse getDriverRatingSummary(String driverId) {
        Double average = ratingRepository.averageRatingForDriver(driverId);
        long count = ratingRepository.countByDriverId(driverId);
        return new DriverRatingSummaryResponse(driverId, average == null ? 0.0 : average, count);
    }

    public List<RatingResponse> getRatingsByCustomer(String customerId) {
        return ratingRepository.findByCustomerId(customerId).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    private RatingResponse toResponse(DriverRatingFeedbackEntity feedback) {
        return new RatingResponse(
                feedback.getId(),
                feedback.getRideId(),
                feedback.getCustomerId(),
                feedback.getDriverId(),
                feedback.getRating(),
                feedback.getComment(),
                feedback.getCreatedAt() != null ? feedback.getCreatedAt().toString() : null
        );
    }
}
