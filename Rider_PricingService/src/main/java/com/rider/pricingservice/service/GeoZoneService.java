package com.rider.pricingservice.service;



import com.rider.pricingservice.domain.AmountCurrency;
import com.rider.pricingservice.shared.money.Money;
import com.rider.pricingservice.config.MoneyProperties;
import com.rider.pricingservice.domain.GeoZoneEntity;
import com.rider.pricingservice.domain.PricingConstants;
import com.rider.pricingservice.domain.VehicleTypeCodes;
import com.rider.pricingservice.domain.ZoneType;
import com.rider.pricingservice.dto.GeoZoneRequest;
import com.rider.pricingservice.dto.GeoZoneResponse;
import com.rider.pricingservice.dto.ZoneSurgeOverrideRequest;
import com.rider.pricingservice.dto.ZoneSurgeOverrideResponse;
import com.rider.pricingservice.exception.ForbiddenException;
import com.rider.pricingservice.exception.NotFoundException;
import com.rider.pricingservice.exception.PricingException;
import com.rider.pricingservice.repository.GeoZoneRepository;
import com.rider.pricingservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Geo zones of the admin console's Fare Engine: CRUD (with the service-area fields), the zone lists other services read
 * (Dispatch's airport queue) and the manual zone surge Rider_AdminAPI sets. Every write clears the zone cache used by
 * fare estimates. A caller reaches its own organization's zones plus the shared ones, never another organization's,
 * and may change only its own (a caller without an organization only the shared ones).
 */
@Service
@RequiredArgsConstructor
public class GeoZoneService {

    private final GeoZoneRepository geoZoneRepository;
    private final GeoZoneCatalog geoZoneCatalog;
    private final Clock clock;
    /** Checks a zone's vehicle-type codes against the Config catalogue on admin writes (fails open). */
    private final VehicleTypeCheck vehicleTypeCheck;
    /** Currency a new zone is recorded in (an existing zone keeps its own). */
    private final MoneyProperties moneyProperties;

    @Transactional(readOnly = true)
    public List<GeoZoneResponse> list() {
        return geoZoneRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(zone -> TenantAccess.canReadCatalog(zone.getTenantId())).map(this::toResponse).toList();
    }

    /**
     * Active zones that apply to the caller's organization (own and shared), highest priority first; with a
     * {@code cityCode} only that city's zones plus zones with no city.
     */
    @Transactional(readOnly = true)
    public List<GeoZoneResponse> listActive(String cityCode) {
        return GeoZoneMatcher.forCity(geoZoneRepository.findActiveForTenant(TenantAccess.stamp()),
                CityResolver.normalize(cityCode)).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public GeoZoneResponse get(String id) {
        return toResponse(find(id));
    }

    @Transactional
    public GeoZoneResponse create(GeoZoneRequest request) {
        validate(request);
        GeoZoneEntity entity = new GeoZoneEntity();
        entity.setId(UUID.randomUUID().toString());
        entity.setCreatedAt(clock.instant());
        entity.setTenantId(TenantAccess.stamp());
        apply(entity, request);
        GeoZoneEntity saved = geoZoneRepository.save(entity);
        geoZoneCatalog.invalidateAfterCommit();
        return toResponse(saved);
    }

    @Transactional
    public GeoZoneResponse update(String id, GeoZoneRequest request) {
        validate(request);
        GeoZoneEntity entity = findWritable(id);
        apply(entity, request);
        GeoZoneEntity saved = geoZoneRepository.save(entity);
        geoZoneCatalog.invalidateAfterCommit();
        return toResponse(saved);
    }

    @Transactional
    public void delete(String id) {
        geoZoneRepository.delete(findWritable(id));
        geoZoneCatalog.invalidateAfterCommit();
    }

    /** Zones of the caller's scope with a manual surge that has not expired. */
    @Transactional(readOnly = true)
    public List<ZoneSurgeOverrideResponse> listSurgeOverrides() {
        Instant now = clock.instant();
        return geoZoneRepository.findActiveForTenant(TenantAccess.stamp()).stream()
                .filter(zone -> zone.hasActiveSurge(now))
                .map(zone -> ZoneSurgeOverrideResponse.from(zone, now))
                .toList();
    }

    /** Sets (or replaces) the zone's manual surge; it applies to fares while the zone and pricing zones are on. */
    @Transactional
    public ZoneSurgeOverrideResponse setSurgeOverride(String id, ZoneSurgeOverrideRequest request) {
        Instant now = clock.instant();
        validateSurge(request, now);
        GeoZoneEntity zone = findWritable(id);
        zone.setSurgeMultiplier(request.multiplier().setScale(PricingConstants.MONEY_SCALE, RoundingMode.HALF_UP));
        zone.setSurgeExpiresAt(request.expiresAt());
        zone.setSurgeSetBy(request.setBy() == null || request.setBy().isBlank() ? null : request.setBy().trim());
        zone.setUpdatedAt(now);
        GeoZoneEntity saved = geoZoneRepository.save(zone);
        geoZoneCatalog.invalidateAfterCommit();
        return ZoneSurgeOverrideResponse.from(saved, now);
    }

    /** Removes the zone's manual surge (no error when it had none). */
    @Transactional
    public ZoneSurgeOverrideResponse clearSurgeOverride(String id) {
        Instant now = clock.instant();
        GeoZoneEntity zone = findWritable(id);
        zone.setSurgeMultiplier(null);
        zone.setSurgeExpiresAt(null);
        zone.setSurgeSetBy(null);
        zone.setUpdatedAt(now);
        GeoZoneEntity saved = geoZoneRepository.save(zone);
        geoZoneCatalog.invalidateAfterCommit();
        return ZoneSurgeOverrideResponse.from(saved, now);
    }

    /** A zone the caller may see: its organization's own or a shared one; another organization's looks absent. */
    private GeoZoneEntity find(String id) {
        return geoZoneRepository.findById(id)
                .filter(zone -> TenantAccess.canReadCatalog(zone.getTenantId()))
                .orElseThrow(() -> new NotFoundException("Geo zone not found: " + id));
    }

    /** A zone the caller may change: an organization its own rows, a caller without one only the shared rows. */
    private GeoZoneEntity findWritable(String id) {
        GeoZoneEntity zone = find(id);
        if (!TenantAccess.canWriteCatalog(zone.getTenantId())) {
            throw new ForbiddenException("This geo zone belongs to a different scope and cannot be changed here.");
        }
        return zone;
    }

    private void apply(GeoZoneEntity entity, GeoZoneRequest request) {
        entity.setName(request.getName().trim());
        entity.setCity(request.getCity() == null || request.getCity().isBlank() ? null : request.getCity().trim());
        entity.setPolygonCoordinates(new ArrayList<>(request.getPolygonCoordinates()));
        entity.setBaseFareOverride(request.getBaseFareOverride() == null ? BigDecimal.ZERO : request.getBaseFareOverride().value());
        entity.setPerKmOverride(request.getPerKmOverride());
        if (request.getActive() != null) {
            entity.setActive(request.getActive());
        }
        if (request.getZoneType() != null && !request.getZoneType().isBlank()) {
            entity.setZoneType(ZoneType.fromValue(request.getZoneType()));
        }
        if (request.getPickupFee() != null) {
            entity.setPickupFee(request.getPickupFee().value().setScale(PricingConstants.MONEY_SCALE, RoundingMode.HALF_UP));
        }
        if (request.getDropFee() != null) {
            entity.setDropFee(request.getDropFee().value().setScale(PricingConstants.MONEY_SCALE, RoundingMode.HALF_UP));
        }
        if (request.getVehicleTypes() != null) {
            entity.setVehicleTypes(normalizeVehicleTypes(request.getVehicleTypes()));
        }
        if (request.getPickupAllowed() != null) {
            entity.setPickupAllowed(request.getPickupAllowed());
        }
        if (request.getPriority() != null) {
            entity.setPriority(request.getPriority());
        }
        if (request.getQueueEnabled() != null) {
            entity.setQueueEnabled(request.getQueueEnabled());
        }
        // A zone keeps the currency it is stored in; a new zone takes the request's, else the configured one.
        entity.recordAmountsIn(AmountCurrency.firstSet(requestCurrency(request), moneyProperties.getCurrency()));
        entity.setUpdatedAt(clock.instant());
    }

    /** Codes of the listed types (comma lists split, duplicates dropped, order kept). */
    private static List<String> normalizeVehicleTypes(List<String> values) {
        Set<String> names = new LinkedHashSet<>();
        for (String value : values) {
            if (value == null) {
                continue;
            }
            for (String part : value.split(PricingConstants.VEHICLE_TYPES_SEPARATOR)) {
                String type = VehicleTypeCodes.normalize(part);
                if (type != null) {
                    names.add(type);
                }
            }
        }
        return new ArrayList<>(names);
    }

    private void validate(GeoZoneRequest request) {
        if (request == null || request.getName() == null || request.getName().isBlank()) {
            throw new PricingException("name: must not be blank");
        }
        List<double[]> points = request.getPolygonCoordinates();
        if (points == null || points.size() < PricingConstants.MIN_POLYGON_POINTS) {
            throw new PricingException("polygonCoordinates: a zone needs at least " + PricingConstants.MIN_POLYGON_POINTS + " points");
        }
        for (double[] point : points) {
            if (point == null || point.length != 2
                    || Double.isNaN(point[0]) || Double.isNaN(point[1])
                    || point[0] < -90 || point[0] > 90 || point[1] < -180 || point[1] > 180) {
                throw new PricingException("polygonCoordinates: every point must be [latitude, longitude]");
            }
        }
        if (request.getBaseFareOverride() != null && request.getBaseFareOverride().value().signum() < 0) {
            throw new PricingException("baseFareOverride: must not be negative");
        }
        if (request.getPerKmOverride() != null && request.getPerKmOverride().signum() < 0) {
            throw new PricingException("perKmOverride: must not be negative");
        }
        if (request.getZoneType() != null && !request.getZoneType().isBlank()) {
            try {
                ZoneType.fromValue(request.getZoneType());
            } catch (IllegalArgumentException e) {
                throw new PricingException("zoneType: must be one of " + List.of(ZoneType.values()));
            }
        }
        requireFee("pickupFee", Money.valueOf(request.getPickupFee()));
        requireFee("dropFee", Money.valueOf(request.getDropFee()));
        if (request.getPriority() != null && (request.getPriority() < PricingConstants.ZONE_PRIORITY_MIN
                || request.getPriority() > PricingConstants.ZONE_PRIORITY_MAX)) {
            throw new PricingException("priority: must be between " + PricingConstants.ZONE_PRIORITY_MIN
                    + " and " + PricingConstants.ZONE_PRIORITY_MAX);
        }
        if (request.getVehicleTypes() != null) {
            List<String> codes;
            try {
                codes = normalizeVehicleTypes(request.getVehicleTypes());
            } catch (IllegalArgumentException e) {
                throw new PricingException("vehicleTypes: " + e.getMessage());
            }
            for (String code : codes) {
                if (vehicleTypeCheck.isUnknown(code)) {
                    throw new PricingException("vehicleTypes: Unknown vehicle type: " + code);
                }
            }
        }
    }

    /** The currency the request names for its amounts (base fare override, then the fees); null when it names none. */
    private static String requestCurrency(GeoZoneRequest request) {
        return AmountCurrency.firstSet(Money.codeOf(request.getBaseFareOverride()),
                AmountCurrency.firstSet(Money.codeOf(request.getPickupFee()), Money.codeOf(request.getDropFee())));
    }

    private GeoZoneResponse toResponse(GeoZoneEntity zone) {
        return GeoZoneResponse.from(zone, moneyProperties.getCurrency());
    }

    private static void requireFee(String field, BigDecimal fee) {
        if (fee != null && (fee.signum() < 0 || fee.compareTo(PricingConstants.ZONE_FEE_MAX) > 0)) {
            throw new PricingException(field + ": must be between 0 and " + PricingConstants.ZONE_FEE_MAX);
        }
    }

    private static void validateSurge(ZoneSurgeOverrideRequest request, Instant now) {
        if (request == null || request.multiplier() == null
                || request.multiplier().compareTo(PricingConstants.ZONE_SURGE_MIN) < 0
                || request.multiplier().compareTo(PricingConstants.ZONE_SURGE_MAX) > 0) {
            throw new PricingException("multiplier: must be between " + PricingConstants.ZONE_SURGE_MIN
                    + " and " + PricingConstants.ZONE_SURGE_MAX);
        }
        if (request.expiresAt() != null && !request.expiresAt().isAfter(now)) {
            throw new PricingException("expiresAt: must be in the future");
        }
        if (request.setBy() != null && request.setBy().trim().length() > PricingConstants.SURGE_SET_BY_MAX_LENGTH) {
            throw new PricingException("setBy: must be at most " + PricingConstants.SURGE_SET_BY_MAX_LENGTH + " characters");
        }
    }
}
