package com.rider.dispatchservice.driver.dto;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class AcceptanceRateResponse {
    String driverId;
    double acceptanceRate;
}
