package com.rider.locationservice.location.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ReverseGeocodeRequest {
    @NotNull
    private Double latitude;
    @NotNull
    private Double longitude;
}
