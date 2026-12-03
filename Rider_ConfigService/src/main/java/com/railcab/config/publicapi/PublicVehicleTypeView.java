package com.railcab.config.publicapi;

import com.railcab.config.vehicle.dto.VehicleTypeRequests.VehicleTypeView;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A vehicle type as the customer and driver apps see it: what to show and how many passengers it seats. None of the admin
 * fields (who changed it, when, whether it is shared) leave the service on this open endpoint.
 */
@Schema(description = "A vehicle type a rider can book, with the passengers it seats.")
public record PublicVehicleTypeView(String code, String name, String category, int passengerCapacity, boolean airConditioned,
                                    String icon, int sortOrder) {

    /** The public shape of an admin view. */
    public static PublicVehicleTypeView of(VehicleTypeView view) {
        return new PublicVehicleTypeView(view.code(), view.name(), view.category(), view.passengerCapacity(),
                view.airConditioned(), view.icon(), view.sortOrder());
    }
}
