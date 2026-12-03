package com.rider.pricingservice.service;



import com.rider.pricingservice.domain.AmountCurrency;
import com.rider.pricingservice.shared.money.Money;
import java.math.BigDecimal;
import com.rider.pricingservice.config.MoneyProperties;
import com.rider.pricingservice.domain.FareConfigEntity;
import com.rider.pricingservice.domain.PricingConstants;
import com.rider.pricingservice.domain.SurgeSettingsEmbeddable;
import com.rider.pricingservice.domain.VehicleRateEmbeddable;
import com.rider.pricingservice.domain.VehicleTypeCodes;
import com.rider.pricingservice.dto.FareConfigRequest;
import com.rider.pricingservice.dto.FareConfigResponse;
import com.rider.pricingservice.dto.InternalFareConfigRequest;
import com.rider.pricingservice.exception.ForbiddenException;
import com.rider.pricingservice.exception.NotFoundException;
import com.rider.pricingservice.exception.PricingException;
import com.rider.pricingservice.repository.FareConfigRepository;
import com.rider.pricingservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * A card belongs to an organization (or is shared) and to a city (or is the organization's default card, city null).
 * One card is active per (organization, city): creating an active card or activating one deactivates only the other
 * cards of the same organization and the same city, in the same transaction.
 *
 * <p>Admin CRUD for fare configs — the data-driven rate cards FareCalculationService reads
 * from. Deliberately no city/region field yet: HLD calls for "do not hard-code
 * city-specific prices", which this satisfies by making rates DB-backed and swappable via
 * activate(); multi-city rate-card selection (i.e. more than one *active* config at a time,
 * keyed by city) is left for a later iteration — see README "Not Implemented Yet".
 */
@Service
@RequiredArgsConstructor
public class FareConfigService {

    private final FareConfigRepository fareConfigRepository;
    private final FareConfigCache fareConfigCache;
    /** Checks a rate card's vehicle-type codes against the Config catalogue on admin writes (fails open). */
    private final VehicleTypeCheck vehicleTypeCheck;
    /** Currency a new rate card is recorded in. */
    private final MoneyProperties moneyProperties;

    public List<FareConfigResponse> list() {
        return list(null);
    }

    /**
     * Cards the caller may see, newest first; with a {@code cityCode} only that city's cards (case-insensitive).
     * Without one every card is listed (default and city cards).
     */
    public List<FareConfigResponse> list(String cityCode) {
        String city = CityResolver.normalize(cityCode);
        return fareConfigRepository.findAllByOrderByEffectiveFromDesc().stream()
                .filter(config -> TenantAccess.canReadCatalog(config.getTenantId()))
                .filter(config -> city == null || city.equals(CityResolver.normalize(config.getCityCode())))
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public FareConfigResponse create(FareConfigRequest request) {
        FareConfigEntity entity = buildEntity(request, type -> type.toUpperCase());
        entity.setActive(request.isActive());
        entity.setTenantId(TenantAccess.stamp());

        if (request.isActive()) {
            deactivateOthersOfCity(null, entity.getCityCode());
        }

        FareConfigEntity saved = fareConfigRepository.save(entity);
        fareConfigCache.invalidateAfterCommit();
        return toResponse(saved);
    }

    /** Active default config for the internal admin API; 404 (NotFoundException) if none is active. */
    @Transactional(readOnly = true)
    public FareConfigResponse getActive() {
        return getActive(null);
    }

    /**
     * The card that prices fares in {@code cityCode} (null = the default card) for the caller's organization: city
     * card, else default card, own before shared; 404 (NotFoundException) if none is active.
     */
    @Transactional(readOnly = true)
    public FareConfigResponse getActive(String cityCode) {
        String city = CityResolver.normalize(cityCode);
        return (city == null ? fareConfigRepository.findActiveFor(TenantAccess.stamp())
                        : fareConfigRepository.findActiveFor(TenantAccess.stamp(), city))
                .map(this::toResponse)
                .orElseThrow(() -> new NotFoundException("No active fare config"));
    }

    /**
     * Internal admin API create: validates rates (non-negative, finite, known vehicle types),
     * stores the new config with effectiveFrom=now and makes it the ONLY active config — the
     * deactivation of the previous active config(s) and the insert share one transaction.
     * The request's {@code active} flag is ignored. Vehicle-rate keys are normalized to
     * vehicle-type codes (e.g. "Cab Economy" / "cab_economy" -> "CAB_ECONOMY"; any code of the Config catalogue is accepted),
     * which is the key FareCalculationService looks rates up by.
     */
    @Transactional
    public FareConfigResponse createActiveForAdmin(InternalFareConfigRequest request) {
        validateForAdmin(request);
        FareConfigEntity entity = buildEntity(request, VehicleTypeCodes::normalize);
        entity.setActive(true);
        entity.setTenantId(TenantAccess.stamp());
        String createdBy = request.getCreatedBy();
        entity.setCreatedBy(createdBy == null || createdBy.isBlank() ? null : createdBy.trim());

        deactivateOthersOfCity(null, entity.getCityCode());
        FareConfigEntity saved = fareConfigRepository.save(entity);
        fareConfigCache.invalidateAfterCommit();
        return toResponse(saved);
    }

    private void validateForAdmin(InternalFareConfigRequest request) {
        if (request.getVehicleRates() == null || request.getVehicleRates().isEmpty()) {
            throw new PricingException("vehicleRates: must not be empty");
        }
        java.util.Set<String> seen = new java.util.HashSet<>();
        request.getVehicleRates().forEach((type, dto) -> {
            String vehicleType;
            try {
                vehicleType = VehicleTypeCodes.normalize(type);
            } catch (IllegalArgumentException e) {
                throw new PricingException("vehicleRates: unknown vehicle type '" + type + "'");
            }
            if (vehicleType == null) {
                throw new PricingException("vehicleRates: vehicle type key must not be blank");
            }
            if (vehicleTypeCheck.isUnknown(vehicleType)) {
                throw new PricingException("vehicleRates: unknown vehicle type '" + type + "'");
            }
            if (!seen.add(vehicleType)) {
                throw new PricingException("vehicleRates: duplicate vehicle type '" + vehicleType + "'");
            }
            if (dto == null) {
                throw new PricingException("vehicleRates." + vehicleType + ": must not be null");
            }
            String prefix = "vehicleRates." + vehicleType + ".";
            requireNonNegative(prefix + "baseFare", Money.valueOf(dto.getBaseFare()));
            requireNonNegative(prefix + "perKmRate", dto.getPerKmRate());
            requireNonNegative(prefix + "perMinuteRate", dto.getPerMinuteRate());
            requireNonNegative(prefix + "minimumFare", Money.valueOf(dto.getMinimumFare()));
            requireNonNegative(prefix + "nightChargePct", dto.getNightChargePct());
            requireNonNegative(prefix + "waitingChargePerMin", dto.getWaitingChargePerMin());
        });
        validateCityCode(request.getCityCode());
        FareConfigRequest.SurgeSettingsDto surge = request.getSurgeSettings();
        if (surge != null) {
            requireNonNegative("surgeSettings.maxSurgeMultiplier", surge.getMaxSurgeMultiplier());
            requireNonNegative("surgeSettings.triggerDriverCountBelow", surge.getTriggerDriverCountBelow());
            requireNonNegative("surgeSettings.triggerRideRequestsAbove", surge.getTriggerRideRequestsAbove());
        }
    }

    private static void validateCityCode(String cityCode) {
        String city = CityResolver.normalize(cityCode);
        if (city != null && city.length() > PricingConstants.CITY_CODE_MAX_LENGTH) {
            throw new PricingException("cityCode: must be at most " + PricingConstants.CITY_CODE_MAX_LENGTH + " characters");
        }
    }

    private static void requireNonNegative(String field, BigDecimal value) {
        if (value == null || value.signum() < 0) {
            throw new PricingException(field + ": must be a non-negative number");
        }
    }

    private static void requireNonNegative(String field, double value) {
        if (Double.isNaN(value) || Double.isInfinite(value) || value < 0) {
            throw new PricingException(field + ": must be a non-negative number");
        }
    }

    private FareConfigEntity buildEntity(FareConfigRequest request, UnaryOperator<String> keyNormalizer) {
        FareConfigEntity entity = new FareConfigEntity();
        entity.setId(UUID.randomUUID().toString());
        entity.setEffectiveFrom(Instant.now());
        entity.setCityCode(CityResolver.normalize(request.getCityCode()));

        Map<String, VehicleRateEmbeddable> rates = new LinkedHashMap<>();
        request.getVehicleRates().forEach((type, dto) -> {
            VehicleRateEmbeddable embeddable = new VehicleRateEmbeddable();
            embeddable.setBaseFare(Money.valueOf(dto.getBaseFare()));
            embeddable.setPerKmRate(dto.getPerKmRate());
            embeddable.setPerMinuteRate(dto.getPerMinuteRate());
            embeddable.setMinimumFare(Money.valueOf(dto.getMinimumFare()));
            embeddable.setNightChargePct(dto.getNightChargePct());
            embeddable.setWaitingChargePerMin(dto.getWaitingChargePerMin());
            // The rate is recorded in the currency the request names for its base fare, else the configured one.
            embeddable.recordAmountsIn(AmountCurrency.firstSet(Money.codeOf(dto.getBaseFare()), moneyProperties.getCurrency()));
            rates.put(keyNormalizer.apply(type), embeddable);
        });
        entity.setVehicleRates(rates);

        if (request.getSurgeSettings() != null) {
            SurgeSettingsEmbeddable surge = new SurgeSettingsEmbeddable();
            surge.setMaxSurgeMultiplier(request.getSurgeSettings().getMaxSurgeMultiplier());
            surge.setTriggerDriverCountBelow(request.getSurgeSettings().getTriggerDriverCountBelow());
            surge.setTriggerRideRequestsAbove(request.getSurgeSettings().getTriggerRideRequestsAbove());
            entity.setSurgeSettings(surge);
        }
        return entity;
    }

    @Transactional
    public FareConfigResponse activate(String id) {
        FareConfigEntity entity = fareConfigRepository.findById(id)
                .filter(config -> TenantAccess.canReadCatalog(config.getTenantId()))
                .orElseThrow(() -> new NotFoundException("Fare config not found: " + id));
        if (!TenantAccess.canWriteCatalog(entity.getTenantId())) {
            throw new ForbiddenException("This fare config belongs to a different scope and cannot be changed here.");
        }
        deactivateOthersOfCity(id, entity.getCityCode());
        entity.setActive(true);
        entity.setEffectiveFrom(Instant.now());
        FareConfigEntity saved = fareConfigRepository.save(entity);
        fareConfigCache.invalidateAfterCommit();
        return toResponse(saved);
    }

    /** Deactivates the active cards of the caller's scope and {@code cityCode} (null = default cards) but {@code keepId}. */
    private void deactivateOthersOfCity(String keepId, String cityCode) {
        String tenantId = TenantAccess.stamp();
        String city = CityResolver.normalize(cityCode);
        fareConfigRepository.findAll().forEach(existing -> {
            // Only the cards of the same scope (the caller's organization, or the shared ones) and of the same city
            // compete for "active".
            if (existing.isActive() && !existing.getId().equals(keepId)
                    && Objects.equals(existing.getTenantId(), tenantId)
                    && Objects.equals(CityResolver.normalize(existing.getCityCode()), city)) {
                existing.setActive(false);
                fareConfigRepository.save(existing);
            }
        });
    }

    private FareConfigResponse toResponse(FareConfigEntity entity) {
        Map<String, FareConfigRequest.VehicleRateDto> rates = new LinkedHashMap<>();
        if (entity.getVehicleRates() != null) {
            entity.getVehicleRates().forEach((type, embeddable) -> {
                FareConfigRequest.VehicleRateDto dto = new FareConfigRequest.VehicleRateDto();
                String currency = AmountCurrency.firstSet(embeddable.getBaseFareCurrency(), moneyProperties.getCurrency());
                dto.setBaseFare(Money.ofNullable(embeddable.getBaseFare(), currency));
                dto.setPerKmRate(embeddable.getPerKmRate());
                dto.setPerMinuteRate(embeddable.getPerMinuteRate());
                dto.setMinimumFare(Money.ofNullable(embeddable.getMinimumFare(),
                        AmountCurrency.firstSet(embeddable.getMinimumFareCurrency(), currency)));
                dto.setNightChargePct(embeddable.getNightChargePct());
                dto.setWaitingChargePerMin(embeddable.getWaitingChargePerMin());
                rates.put(type, dto);
            });
        }

        FareConfigRequest.SurgeSettingsDto surgeDto = null;
        if (entity.getSurgeSettings() != null) {
            surgeDto = new FareConfigRequest.SurgeSettingsDto();
            surgeDto.setMaxSurgeMultiplier(entity.getSurgeSettings().getMaxSurgeMultiplier());
            surgeDto.setTriggerDriverCountBelow(entity.getSurgeSettings().getTriggerDriverCountBelow());
            surgeDto.setTriggerRideRequestsAbove(entity.getSurgeSettings().getTriggerRideRequestsAbove());
        }

        return FareConfigResponse.builder()
                .id(entity.getId())
                .active(entity.isActive())
                .effectiveFrom(entity.getEffectiveFrom())
                .createdBy(entity.getCreatedBy())
                .cityCode(entity.getCityCode())
                .vehicleRates(rates)
                .surgeSettings(surgeDto)
                .build();
    }
}
