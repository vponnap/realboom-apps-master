package com.rider.admin.fare.repository;

import com.rider.admin.fare.model.FareConfig;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Persistence port for fare configs. (Geo zones are not handled here: they live in Rider_PricingService.) Implementations (rider.admin.persistence.type):
 * {@code mongo} -> mongo.MongoFareRepository (Admin's own fare_configs collection);
 * {@code postgres} -> pricing.PricingFareRepository (fare configs owned by Rider_PricingService).
 */
public interface FareRepository {

    Optional<FareConfig> findActiveConfig();

    /** Makes {@code config} the only active fare config (effectiveFrom/createdBy already set) and returns it. */
    FareConfig activate(FareConfig config);

    /**
     * Rates from a legacy snake_case {@code vehicle_rates} document, for configs written before the
     * camelCase model -- only the Mongo store can hold those; empty everywhere else.
     */
    default Map<String, FareConfig.VehicleRate> legacyVehicleRates() {
        return Map.of();
    }
}
