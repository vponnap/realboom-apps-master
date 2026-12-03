package com.rider.dispatchservice.driver.dto;

import com.rider.dispatchservice.driver.model.DriverStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UpdateDriverStatusRequest {
    @NotNull
    private DriverStatus status;
}
