package com.rider.admin.vehicle.model;

import com.rider.admin.shared.enums.VehicleStatus;
import com.rider.admin.shared.enums.VehicleType;
import lombok.Data;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import com.rider.admin.shared.persistence.DocumentTable;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

@Data
@Document(collection = "vehicles")
@DocumentTable("vehicles")
public class Vehicle implements com.rider.admin.shared.persistence.TenantOwned {

    @Id
    private String id;

    /** Organization assigned by the verified caller; legacy null records belong to default. */
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String tenantId;

    @Indexed(unique = true)
    private String vehicleNumber;

    private String make;
    private String model;
    private int year;
    private String color;
    private VehicleType vehicleType;
    private VehicleStatus status = VehicleStatus.PENDING_VERIFICATION;

    private String vendorId;
    private String currentDriverId;

    // GPS
    private double latitude;
    private double longitude;
    private Instant locationUpdatedAt;

    // Key expiry dates
    private Instant insuranceExpiry;
    private Instant fitnessExpiry;
    private Instant permitExpiry;

    private String rejectionReason;
    private String verifiedBy;
    private Instant verifiedAt;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;
}
