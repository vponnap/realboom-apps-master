package com.rider.locationservice.location.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class GeocodeRequest {
    @NotBlank
    private String query;
    private Double latitude;
    private Double longitude;
}
