package com.rider.locationservice.maps.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class PlaceSuggestion {
    private String name;
    private String label;
    private String city;
    private String state;
    private String country;
    private Double latitude;
    private Double longitude;
}
