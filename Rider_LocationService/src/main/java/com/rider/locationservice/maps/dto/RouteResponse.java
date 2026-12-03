package com.rider.locationservice.maps.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class RouteResponse {
    private Double distanceKm;
    private Double durationMinutes;
    private List<RoutePoint> geometry;
    /** True for the straight-line estimate used when the provider could not answer; never sent, never cached. */
    @JsonIgnore
    private boolean estimated;
}
