package com.rider.dispatchservice.driver.dto;

import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverStatus;
import com.rider.dispatchservice.shared.VehicleTypeCodes;
import lombok.Builder;
import lombok.Value;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Value
@Builder(toBuilder = true)
public class DriverResponse {
    String id;
    String name;
    String phoneNumber;
    String email;
    String city;
    String profileImageUrl;
    /** Shown as its display name ("Cab Economy"), as the API always has. */
    String vehicleType;
    String vehicleNumber;
    String vehicleModel;
    String licenseNumber;
    /** ISO yyyy-MM-dd; null when not given. */
    LocalDate dateOfBirth;
    DriverStatus status;
    Boolean isDriverOnline;
    LocalDateTime lastActiveAt;
    LocalDateTime createdAt;
    LocalDateTime updatedAt;
    /** Hours online since midnight; only filled by the driver's own read and status calls. */
    Double onlineHoursToday;

    public static DriverResponse from(DriverEntity e) {
        return DriverResponse.builder()
                .id(e.getId())
                .name(e.getName())
                .phoneNumber(e.getPhoneNumber())
                .email(e.getEmail())
                .city(e.getCity())
                .profileImageUrl(e.getProfileImageUrl())
                .vehicleType(VehicleTypeCodes.displayName(e.getVehicleType()))
                .vehicleNumber(e.getVehicleNumber())
                .vehicleModel(e.getVehicleModel())
                .licenseNumber(e.getLicenseNumber())
                .dateOfBirth(e.getDateOfBirth())
                .status(e.getStatus())
                .isDriverOnline(e.getIsDriverOnline())
                .lastActiveAt(e.getLastActiveAt())
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .build();
    }
}
