package com.rider.onboardingservice.vehicletype.application;

import com.rider.onboardingservice.vehicletype.domain.VehicleTypeOption;

import java.util.List;

/** Port: the vehicle types an organization offers, as Rider_ConfigService's catalogue says. */
public interface VehicleTypeCatalog {

    /**
     * The types available to the organization, in the catalogue's display order: with a city, those switched on there
     * (the city's own switch, else the type's default); without one, those that are on by default.
     *
     * @param tenantId organization id, or null for the shared types only
     * @param cityCode upper-case city code, or null
     * @throws VehicleTypeCatalogUnavailableException when Config gives no usable answer (down, timed out, garbage)
     * @throws UnknownCityException                   when Config does not know the city
     */
    List<VehicleTypeOption> available(String tenantId, String cityCode);
}
