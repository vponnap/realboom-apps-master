package com.rider.customerservice.customer.entity;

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
 * customer/persistence/jpa/TrustedContactAlertEntity.java. Note: emitting the actual alert
 * (SMS/push to the trusted contact) is Ride's/NMS's job — this table only records that an
 * alert happened, for the customer-facing history surface. No write endpoint is exposed
 * for it in this service's initial API surface (out of the 7 required Customer endpoints);
 * the table/entity is carried over for schema completeness and future read access.
 */
@Entity
@Table(name = "trusted_contact_alerts")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TrustedContactAlertEntity {

    @Id
    private String id;

    private String rideId;
    private String customerId;
    private String contactName;
    private String contactPhone;
    private String alertType;
    private LocalDateTime sentAt;
}
