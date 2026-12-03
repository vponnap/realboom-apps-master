package com.rider.dispatchservice.driver.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.railcab.phone.validation.ValidPhone;
import com.rider.dispatchservice.driver.DriverValidationConstants;
import com.rider.dispatchservice.shared.VehicleTypeCodes;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Data
public class UpsertDriverRequest {
    /**
     * Caller-supplied id for {@link com.rider.dispatchservice.driver.service.DriverProfileService#create},
     * used as-is instead of a server-generated UUID — required so a driver's profile row here
     * shares the same id as their Rider_UAM identity (the JWT's {@code sub} claim), matching
     * {@code CreateCustomerRequest.customerId}'s pattern on Rider_CustomerService. Ignored by
     * {@link com.rider.dispatchservice.driver.service.DriverProfileService#update}.
     */
    private String driverId;
    /** Full name, trimmed: letters (any script), spaces, '.', apostrophe and hyphen; no digits. */
    @NotBlank
    @Size(min = DriverValidationConstants.DRIVER_NAME_MIN_LENGTH, max = DriverValidationConstants.DRIVER_NAME_MAX_LENGTH,
            message = DriverValidationConstants.DRIVER_NAME_LENGTH_MESSAGE)
    @Pattern(regexp = DriverValidationConstants.PERSON_NAME_PATTERN, message = DriverValidationConstants.PERSON_NAME_MESSAGE)
    private String name;
    @NotBlank
    @ValidPhone
    private String phoneNumber;
    private String email;
    private String city;
    private String profileImageUrl;
    /** Vehicle-type code; a display name ("Cab Economy") is read as the code. */
    private String vehicleType;

    public void setVehicleType(String value) {
        this.vehicleType = VehicleTypeCodes.normalize(value);
    }

    public void setName(String value) {
        this.name = value == null ? null : value.trim();
    }
    private String vehicleNumber;
    private String vehicleModel;
    private String licenseNumber;
    /**
     * Optional date of birth (ISO {@code yyyy-MM-dd}); must meet {@code dispatch.driver.min-age-years}. On update a null
     * leaves the stored date unchanged.
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    private LocalDate dateOfBirth;
    /** Optional payout bank account given at registration; used by create only, ignored by update. */
    @Valid
    private PayoutAccountRequest payoutAccount;
}
