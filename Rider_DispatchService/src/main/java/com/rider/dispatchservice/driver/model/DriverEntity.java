package com.rider.dispatchservice.driver.model;

import com.rider.dispatchservice.shared.VehicleTypeCodes;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * JPA mapping for the "drivers" table (schema owned by this service — see
 * db/migration/V1__baseline_schema.sql, copied verbatim from the monolith).
 * Only the identity/profile/status columns this service is responsible for are
 * mapped; the table still has bank/KYC/aadhaar/pan columns from the monolith's
 * schema that belong to a future Driver-Onboarding or Payment service and are
 * intentionally left unmapped here (Hibernate's ddl-auto=validate only checks
 * mapped columns, so this is safe).
 */
@Entity
@Table(name = "drivers")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DriverEntity {

    /**
     * Sets the vehicle type from a code or a display name. Entries cached by an earlier version hold the display name
     * ("Cab Economy"); they are read back through this setter so matching still sees the code.
     */
    public void setVehicleType(String value) {
        this.vehicleType = VehicleTypeCodes.normalizeOrNull(value);
    }


    @Id
    @Column(name = "id")
    private String id;

    @Column(name = "name")
    private String name;

    /** Unique per organization (partial indexes in V6), enforced in code by the organization-scoped existence check. */
    @Column(name = "phone_number")
    private String phoneNumber;

    @Column(name = "email")
    private String email;

    @Column(name = "city")
    private String city;

    @Column(name = "profile_image_url")
    private String profileImageUrl;

    /** Vehicle-type code (stored as it always was: the enum name, e.g. CAB_ECONOMY). */
    @Column(name = "vehicle_type")
    private String vehicleType;

    @Column(name = "vehicle_number")
    private String vehicleNumber;

    @Column(name = "vehicle_model")
    private String vehicleModel;

    @Column(name = "license_number")
    private String licenseNumber;

    /** Optional date of birth given at registration (V10); checked against dispatch.driver.min-age-years. */
    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    // Last-known coordinates mirrored from the Location service for cheap display purposes
    // only. The Location service is the source of truth for live GPS; this service never
    // writes these authoritatively and never uses them for matching (LocationServiceClient
    // is used for that instead).
    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private DriverStatus status = DriverStatus.OFFLINE;

    @Column(name = "is_driver_online", nullable = false)
    @Builder.Default
    private Boolean isDriverOnline = false;

    @Column(name = "online_hours_count")
    private Double onlineHoursCount;

    @Column(name = "last_active_at")
    private LocalDateTime lastActiveAt;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /** Organization (tenant) this record belongs to; null for records created before organizations existed. */
    @Column(name = "tenant_id")
    private String tenantId;
}
