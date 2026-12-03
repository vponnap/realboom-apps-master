package com.rider.customerservice.support.entity;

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
 * support/persistence/jpa/SupportTicketEntity.java. NOT SOS — SOS/safety-alert handling
 * already lives in Rider_RideService.
 */
@Entity
@Table(name = "customer_support_tickets")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SupportTicketEntity {
    @Id
    private String id;
    private String userId;

    /** The organization this record belongs to (the creating caller's session organization); null for records stored before organizations. */
    private String tenantId;
    private String subject;

    @Column(columnDefinition = "text")
    private String message;

    private String rideId;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
