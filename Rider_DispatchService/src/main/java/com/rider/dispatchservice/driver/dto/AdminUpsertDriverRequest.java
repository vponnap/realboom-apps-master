package com.rider.dispatchservice.driver.dto;

import com.railcab.phone.validation.ValidPhone;
import com.rider.dispatchservice.driver.DriverValidationConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Body of {@code PUT /api/v1/internal/admin/drivers/by-phone} (Rider_AdminAPI). Every field
 * except {@code phoneNumber} is optional: on update, null means "leave unchanged".
 */
@Data
public class AdminUpsertDriverRequest {
    @NotBlank
    @ValidPhone
    private String phoneNumber;
    /** Optional full name, trimmed; when given, the same rule as the driver's own profile (no digits). */
    @Size(min = DriverValidationConstants.DRIVER_NAME_MIN_LENGTH, max = DriverValidationConstants.DRIVER_NAME_MAX_LENGTH,
            message = DriverValidationConstants.DRIVER_NAME_LENGTH_MESSAGE)
    @Pattern(regexp = DriverValidationConstants.PERSON_NAME_PATTERN, message = DriverValidationConstants.PERSON_NAME_MESSAGE)
    private String name;
    private String email;

    public void setName(String value) {
        this.name = value == null ? null : value.trim();
    }
    private String city;
    /** Enum name (e.g. {@code CAB_ECONOMY}) or display name (e.g. {@code Cab Economy}), case-insensitive. */
    private String vehicleType;
    private String vehicleNumber;
    private String vehicleModel;
    /**
     * true = approved/reactivated by admin (SUSPENDED -> OFFLINE), false = suspended by admin
     * (status SUSPENDED, offline), null = no status change (new drivers start OFFLINE).
     */
    private Boolean active;
}
