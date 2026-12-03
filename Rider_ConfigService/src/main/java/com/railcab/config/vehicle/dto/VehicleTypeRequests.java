package com.railcab.config.vehicle.dto;

import java.time.Instant;

import com.railcab.config.vehicle.VehicleTypeConstants;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Request and response records of the vehicle-type catalogue API. */
public final class VehicleTypeRequests {

    private VehicleTypeRequests() {
    }

    /** Body (requestObject) of {@code POST /vehicle-types}. */
    @Schema(description = "Create a vehicle type.")
    public record CreateVehicleTypeRequest(
            @NotBlank @Size(min = 2, max = 30) @Schema(description = "Upper case letters, digits and underscores; never renamed", example = "CAB_XL")
            String code,
            @NotBlank @Size(max = VehicleTypeConstants.NAME_MAX_LENGTH) @Schema(example = "Cab XL") String name,
            @NotBlank @Schema(description = "TWO_WHEELER, THREE_WHEELER or FOUR_WHEELER", example = "FOUR_WHEELER") String category,
            @NotNull @Min(VehicleTypeConstants.MIN_CAPACITY) @Max(VehicleTypeConstants.MAX_CAPACITY)
            @Schema(description = "Passengers the type seats", example = "6") Integer passengerCapacity,
            @Schema(description = "Default false") Boolean airConditioned,
            @Size(max = VehicleTypeConstants.ICON_MAX_LENGTH) @Schema(description = "Icon key the apps map to a drawable", example = "cab-xl") String icon,
            @Schema(description = "Position in the list, lowest first; default 0") Integer sortOrder,
            @Schema(description = "On by default (default true); a city can override it") Boolean active) {
    }

    /** Body (requestObject) of {@code PATCH /vehicle-types/{code}}; null fields are left unchanged. The code and category never change. */
    @Schema(description = "Change a vehicle type; fields left out stay as they are.")
    public record UpdateVehicleTypeRequest(
            @Size(max = VehicleTypeConstants.NAME_MAX_LENGTH) String name,
            @Min(VehicleTypeConstants.MIN_CAPACITY) @Max(VehicleTypeConstants.MAX_CAPACITY) Integer passengerCapacity,
            Boolean airConditioned,
            @Size(max = VehicleTypeConstants.ICON_MAX_LENGTH) @Schema(description = "Empty clears it") String icon,
            Integer sortOrder,
            Boolean active) {
    }

    /** Body (requestObject) of {@code PUT /vehicle-types/{code}/cities/{cityCode}}. */
    @Schema(description = "Switch a vehicle type on or off for one city.")
    public record CitySwitchRequest(@NotNull Boolean enabled) {
    }

    /** One vehicle type as served to the admin screen and the apps; {@code availableInCity} is only set when a city was asked for. */
    public record VehicleTypeView(String code, String name, String category, int passengerCapacity, boolean airConditioned,
                                  String icon, int sortOrder, boolean active, Boolean availableInCity, boolean shared,
                                  String createdBy, String updatedBy, Instant createdAt, Instant updatedAt) {
    }

    /** A city's explicit switch for one type; a city without one follows the type's own {@code active} flag. */
    public record CitySwitchView(String cityCode, boolean enabled, String updatedBy, Instant updatedAt) {
    }
}
