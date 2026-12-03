package com.rider.rideservice.entity;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Builder.Default;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** JPA entity backing `sos_alerts` — one row per emergency alert raised during a ride. */
@Entity
@Table(name = "sos_alerts")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SosAlertEntity {

    @Id
    private String id;

    @JsonPropertyDescription("Ride the alert was raised during.")
    @Column(name = "ride_id")
    private String rideId;

    @JsonPropertyDescription("Customer ID or Driver ID — whoever triggered the alert.")
    @Column(name = "user_id")
    private String userId;

    @JsonPropertyDescription("CUSTOMER | DRIVER")
    @Column(name = "user_type")
    private String userType;

    @JsonPropertyDescription("Reporter's latitude at the time of the alert, if available.")
    private Double lat;
    @JsonPropertyDescription("Reporter's longitude at the time of the alert, if available.")
    private Double lng;
    @JsonPropertyDescription("Free-text message supplied by the reporter, if any.")
    private String message;

    @JsonPropertyDescription("NEW | ACKNOWLEDGED | ESCALATED | RESOLVED")
    @Default
    @Column(nullable = false)
    private String status = "NEW";

    @JsonPropertyDescription("When the alert was raised.")
    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @JsonPropertyDescription("Operator (UAM user id) who last acknowledged or resolved the alert.")
    @Column(name = "handled_by")
    private String handledBy;

    @JsonPropertyDescription("When the alert was last acknowledged or resolved.")
    @Column(name = "handled_at")
    private LocalDateTime handledAt;

    @JsonPropertyDescription("Optional operator note recorded with the last status change.")
    @Column(name = "resolution_note")
    private String resolutionNote;

    @JsonPropertyDescription("Set by SosEscalationScheduler when the alert crosses the unresolved-time threshold.")
    @Column(name = "escalated_at")
    private LocalDateTime escalatedAt;

    @JsonPropertyDescription("Organization (tenant) this SOS alert belongs to; null for records created before organizations existed.")
    @Column(name = "tenant_id")
    private String tenantId;
}
