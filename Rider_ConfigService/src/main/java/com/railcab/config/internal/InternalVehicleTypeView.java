package com.railcab.config.internal;

import com.railcab.config.vehicle.dto.VehicleTypeRequests.VehicleTypeView;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * What another service learns about a vehicle type from {@code GET /internal/vehicle-types}: enough to check a code and
 * to show it, nothing about who created it or when. {@code availableInCity} is set only when a city was asked for.
 */
@Schema(description = "A vehicle type as served to other services.")
public record InternalVehicleTypeView(
        String code,
        String name,
        String category,
        int passengerCapacity,
        boolean active,
        @Schema(description = "Whether the type is available in the requested city; null when no city was asked for")
        Boolean availableInCity) {

    /** The compact view of a catalogue row. */
    public static InternalVehicleTypeView of(VehicleTypeView view) {
        return new InternalVehicleTypeView(view.code(), view.name(), view.category(), view.passengerCapacity(),
                view.active(), view.availableInCity());
    }
}
