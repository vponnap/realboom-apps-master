package com.rider.customerservice.rating.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Ported verbatim (package-adapted) from Rider_BookingsAPI's
 * feedback/persistence/jpa/DriverRatingFeedbackEntity.java. Despite the monolith package
 * name "feedback", this is the Rating domain — driver ratings submitted by customers,
 * backed by the `user_feedbacks` table.
 */
@Entity
@Table(name = "user_feedbacks")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DriverRatingFeedbackEntity {
    @Id
    private String id;
    private String driverId;

    /** The organization this record belongs to (the creating caller's session organization); null for records stored before organizations. */
    private String tenantId;
    private String customerId;
    private String rideId;
    private Integer rating;

    @Column(columnDefinition = "text")
    private String comment;

    private LocalDateTime createdAt;
}
