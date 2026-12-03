package com.rider.customerservice.customer.entity;

import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Ported verbatim (package-adapted) from Rider_BookingsAPI's customer/persistence/jpa/EmergencyContactEmbeddable.java. */
@Embeddable
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmergencyContactEmbeddable {
    private String name;
    private String phone;
    private Boolean notifyOnRideStart;
    private Boolean notifyOnRideEnd;
}
