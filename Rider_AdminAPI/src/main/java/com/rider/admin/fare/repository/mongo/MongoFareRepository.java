package com.rider.admin.fare.repository.mongo;

import com.rider.admin.fare.model.FareConfig;
import com.rider.admin.fare.repository.FareRepository;
import com.rider.admin.shared.money.Amounts;
import com.rider.admin.shared.money.MoneyProperties;
import org.bson.Document;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Mongo mode: Admin's own fare_configs collection (original behaviour). */
@Repository
@ConditionalOnProperty(prefix = "rider.admin.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class MongoFareRepository implements FareRepository {

    private final MongoTemplate mongo;
    private final MoneyProperties money;

    public MongoFareRepository(MongoTemplate mongoTemplate, MoneyProperties money) {
        this.mongo = mongoTemplate;
        this.money = money;
    }

    @Override
    public Optional<FareConfig> findActiveConfig() {
        return Optional.ofNullable(mongo.findOne(new Query(Criteria.where("active").is(true)), FareConfig.class));
    }

    @Override
    public FareConfig activate(FareConfig config) {
        mongo.updateMulti(new Query(Criteria.where("active").is(true)), new Update().set("active", false), FareConfig.class);
        config.setActive(true);
        config.fillCurrencies(money.getCurrency());
        return mongo.save(config);
    }

    @Override
    public Map<String, FareConfig.VehicleRate> legacyVehicleRates() {
        Document activeConfig = mongo.findOne(new Query(Criteria.where("active").is(true)), Document.class, "fare_configs");
        if (activeConfig == null || !(activeConfig.get("vehicle_rates") instanceof Map<?, ?> legacyMap)) {
            return Map.of();
        }
        Map<String, FareConfig.VehicleRate> rates = new LinkedHashMap<>();
        legacyMap.forEach((vehicleType, value) -> {
            if (vehicleType != null && value instanceof Map<?, ?> rateMap) {
                rates.put(String.valueOf(vehicleType), toVehicleRate(rateMap));
            }
        });
        return rates;
    }

    private static FareConfig.VehicleRate toVehicleRate(Map<?, ?> source) {
        FareConfig.VehicleRate rate = new FareConfig.VehicleRate();
        rate.setBaseFareValue(amount(source, "baseFare", "base_fare"));
        rate.setPerKmRateValue(amount(source, "perKmRate", "per_km_rate"));
        rate.setPerMinuteRateValue(amount(source, "perMinuteRate", "per_minute_rate"));
        rate.setMinimumFareValue(amount(source, "minimumFare", "minimum_fare"));
        BigDecimal nightChargePct = amount(source, "nightChargePct", "night_charge_pct");
        rate.setNightChargePct(nightChargePct.doubleValue());
        rate.setWaitingChargePerMinValue(amount(source, "waitingChargePerMin", "waiting_charge_per_min"));
        return rate;
    }

    /** The first of {@code keys} that holds a number (or numeric text) as a decimal, zero when none does (as before). */
    private static BigDecimal amount(Map<?, ?> source, String... keys) {
        Object[] values = new Object[keys.length];
        for (int i = 0; i < keys.length; i++) {
            values[i] = source.get(keys[i]);
        }
        return Amounts.orZero(Amounts.firstOf(values));
    }
}
