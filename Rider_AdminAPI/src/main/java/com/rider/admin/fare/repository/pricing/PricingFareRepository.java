package com.rider.admin.fare.repository.pricing;

import com.rider.admin.fare.model.FareConfig;
import com.rider.admin.fare.repository.FareRepository;
import com.rider.admin.integration.pricing.PricingServiceClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Postgres mode: the fare config is owned by Rider_PricingService (the rates FareCalculationService
 * actually charges with), so Admin reads and activates it through Pricing's internal admin API.
 * Geo zones are not handled by Admin at all: they live in Rider_PricingService.
 */
@Repository
@ConditionalOnProperty(prefix = "rider.admin.persistence", name = "type", havingValue = "postgres")
public class PricingFareRepository implements FareRepository {

    private final PricingServiceClient pricing;

    public PricingFareRepository(PricingServiceClient pricing) {
        this.pricing = pricing;
    }

    @Override
    public Optional<FareConfig> findActiveConfig() {
        return pricing.findActive();
    }

    @Override
    public FareConfig activate(FareConfig config) {
        return pricing.createActive(config);
    }
}
