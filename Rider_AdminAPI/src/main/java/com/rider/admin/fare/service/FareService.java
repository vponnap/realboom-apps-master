package com.rider.admin.fare.service;


import com.rider.admin.shared.money.Money;
import com.rider.admin.fare.model.FareConfig;
import com.rider.admin.fare.repository.FareRepository;
import com.rider.admin.shared.enums.VehicleType;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.money.Amounts;
import com.rider.admin.shared.security.AuthContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class FareService {

    private final FareRepository fareRepository;

    public FareConfig getActiveConfig() {
        FareConfig config = fareRepository.findActiveConfig()
                .orElseThrow(() -> riderException.notFound("Active fare config"));
        Map<String, FareConfig.VehicleRate> vehicleRates = config.getVehicleRates();
        if (vehicleRates == null || vehicleRates.isEmpty()) {
            vehicleRates = readLegacyVehicleRates();
        }
        config.setVehicleRates(normalizeVehicleRates(vehicleRates));
        return config;
    }

    public FareConfig updateConfig(FareConfig config, AuthContext auth) {
        config.setEffectiveFrom(Instant.now());
        config.setCreatedBy(auth.getUserId());
        config.setVehicleRates(normalizeVehicleRates(config.getVehicleRates()));
        // Deactivates the previous config and stores this one as the only active config.
        return fareRepository.activate(config);
    }

    public Map<String, Object> calculateFare(String vehicleType, double distanceKm, double durationMinutes, double surgeMultiplier) {
        FareConfig config = getActiveConfig();
        FareConfig.VehicleRate rate = findVehicleRate(config.getVehicleRates(), vehicleType);
        if (rate == null) {
            throw riderException.notFound("Fare rate for vehicle type " + vehicleType);
        }

        BigDecimal baseFare = Amounts.orZero(rate.baseFareValue());
        BigDecimal subtotal = Amounts.money(baseFare
                .add(BigDecimal.valueOf(distanceKm).multiply(Amounts.orZero(rate.perKmRateValue())))
                .add(BigDecimal.valueOf(durationMinutes).multiply(Amounts.orZero(rate.perMinuteRateValue()))));
        BigDecimal surged = Amounts.money(subtotal.multiply(BigDecimal.valueOf(Math.max(surgeMultiplier, 1.0))));
        BigDecimal total = surged.max(Amounts.money(Amounts.orZero(rate.minimumFareValue())));

        return Map.of(
                "vehicleType", vehicleType,
                "distanceKm", distanceKm,
                "durationMinutes", durationMinutes,
                "surgeMultiplier", Math.max(surgeMultiplier, 1.0),
                "baseFare", Money.of(baseFare, rate.getBaseFareCurrency()),
                "subtotal", Money.of(subtotal, rate.getBaseFareCurrency()),
                "totalFare", Money.of(total, rate.getBaseFareCurrency())
        );
    }

    private FareConfig.VehicleRate findVehicleRate(Map<String, FareConfig.VehicleRate> vehicleRates, String vehicleType) {
        if (vehicleRates == null || vehicleType == null || vehicleType.isBlank()) {
            return null;
        }
        FareConfig.VehicleRate direct = vehicleRates.get(vehicleType);
        if (direct != null) {
            return direct;
        }
        String requested = normalizeVehicleType(vehicleType);
        return vehicleRates.entrySet().stream()
                .filter(entry -> normalizeVehicleType(entry.getKey()).equals(requested))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(null);
    }

    private String normalizeVehicleType(String value) {
        return value == null ? "" : value.trim().replace('-', '_').replace(' ', '_').toUpperCase();
    }

    private Map<String, FareConfig.VehicleRate> normalizeVehicleRates(Map<String, FareConfig.VehicleRate> vehicleRates) {
        Map<String, FareConfig.VehicleRate> normalized = new LinkedHashMap<>();
        if (vehicleRates != null) {
            vehicleRates.forEach((vehicleType, rate) -> normalized.put(normalizeVehicleType(vehicleType), rate));
        }
        for (VehicleType type : VehicleType.values()) {
            normalized.putIfAbsent(type.name(), new FareConfig.VehicleRate());
        }
        return normalized;
    }

    private Map<String, FareConfig.VehicleRate> readLegacyVehicleRates() {
        return normalizeVehicleRates(fareRepository.legacyVehicleRates());
    }
}
