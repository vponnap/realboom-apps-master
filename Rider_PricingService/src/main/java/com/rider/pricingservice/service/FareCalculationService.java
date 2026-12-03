package com.rider.pricingservice.service;




import com.rider.pricingservice.config.MoneyProperties;
import com.rider.pricingservice.domain.AmountCurrency;
import com.rider.pricingservice.shared.money.Money;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import com.railcab.configclient.city.ServiceArea;
import com.rider.pricingservice.config.PricingSettings;
import com.rider.pricingservice.domain.DropOutsideAreaPolicy;
import com.rider.pricingservice.domain.FareConfigEntity;
import com.rider.pricingservice.domain.GeoZoneEntity;
import com.rider.pricingservice.domain.NightWindow;
import com.rider.pricingservice.domain.PricingConstants;
import com.rider.pricingservice.domain.VehicleRateEmbeddable;
import com.rider.pricingservice.domain.VehicleTypeCodes;
import com.rider.pricingservice.dto.FareEstimateRequest;
import com.rider.pricingservice.dto.FareEstimateResponse;
import com.rider.pricingservice.dto.WaitingRateResponse;
import com.rider.pricingservice.repository.FareConfigRepository;
import com.rider.pricingservice.security.TenantAccess;
import com.rider.pricingservice.security.FareQuoteService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Fare estimation — ported/expanded from the monolith's booking.service.FareCalculationService, now per city and per
 * area (design CITY_SERVICE_AREA_RADIUS_AND_FARES.md 7.6). The steps run in this order:
 * <ol>
 *   <li>city: the request's {@code cityCode}, else the city containing the pickup ({@link CityResolver});</li>
 *   <li>rate card of that city for the organization (city card, else default card, else the built-in fallback);</li>
 *   <li>pickup-zone base-fare / per-km override (zones only when {@code pricing.zones.enabled} for the city);</li>
 *   <li>subtotal = baseFare + distanceKm*perKmRate + durationMinutes*perMinuteRate + waitingMinutes*waitingChargePerMin;</li>
 *   <li>night charge = subtotal * nightChargePct / 100 inside the city's night window ({@code pricing.nightStart/End},
 *       in the city's time zone);</li>
 *   <li>surge = max(rate-card surge, active manual surge of the pickup zone), applied to subtotal + night charge;</li>
 *   <li>+ pickup-zone fee + drop-zone fee + outside-area fee (with {@code ride.dropOutsideArea=ALLOW_WITH_FEE}:
 *       {@code pricing.outsideArea.perKmFee} x the drop's distance outside the pickup city); fees are not surged;</li>
 *   <li>floored at the minimum fare;</li>
 *   <li>promo (applied by {@link PricingEstimateService}).</li>
 * </ol>
 * A pickup inside a RESTRICTED zone or a zone with pickups off returns {@code pickupAllowed=false} (the price is still
 * computed; Rider_RideService refuses the booking). With every switch at its default (no live config, zones off,
 * fees 0) the result equals the pre-city formula.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FareCalculationService {

    private final FareConfigRepository fareConfigRepository;
    private final SurgeService surgeService;
    private final FareQuoteService fareQuoteService;
    private final FareConfigCache fareConfigCache;
    private final CityResolver cityResolver;
    private final GeoZoneCatalog geoZoneCatalog;
    private final PricingSettings settings;
    private final LongPickupFeeService longPickupFeeService;
    private final Clock clock;
    /** Currency of a fare priced from the built-in fallback rates (a rate card's own currency wins). */
    private final MoneyProperties moneyProperties;

    private record FallbackRate(BigDecimal baseFare, BigDecimal perKmRate, BigDecimal perMinuteRate,
                                 BigDecimal minimumFare, double nightChargePct, BigDecimal waitingChargePerMin) {}

    private static FallbackRate fallback(String baseFare, String perKmRate, String perMinuteRate,
                                         String minimumFare, double nightChargePct, String waitingChargePerMin) {
        return new FallbackRate(new BigDecimal(baseFare), new BigDecimal(perKmRate), new BigDecimal(perMinuteRate),
                new BigDecimal(minimumFare), nightChargePct, new BigDecimal(waitingChargePerMin));
    }

    private static final Map<String, FallbackRate> FALLBACK_RATES = new LinkedHashMap<>();
    static {
        FALLBACK_RATES.put(VehicleTypeCodes.BIKE,        fallback("15.0", "8.0", "1.0", "20.0", 10.0, "1.0"));
        FALLBACK_RATES.put(VehicleTypeCodes.AUTO,        fallback("20.0", "10.0", "1.2", "30.0", 10.0, "1.0"));
        FALLBACK_RATES.put(VehicleTypeCodes.CAB_ECONOMY, fallback("40.0", "12.0", "1.5", "50.0", 15.0, "1.5"));
        FALLBACK_RATES.put(VehicleTypeCodes.CAB_PREMIUM, fallback("60.0", "18.0", "2.0", "70.0", 15.0, "2.0"));
        FALLBACK_RATES.put(VehicleTypeCodes.BATTERY_CAB, fallback("80.0", "25.0", "2.5", "80.0", 20.0, "2.0"));
    }

    /** Rates of one vehicle type after the rate card and the zone override. */
    private record Rates(BigDecimal baseFare, BigDecimal perKmRate, BigDecimal perMinuteRate, BigDecimal minimumFare,
                         double nightChargePct, BigDecimal waitingChargePerMin) {}

    /** Pickup and drop zone of the trip (empty when zones are off or the point is in none). */
    private record Zones(boolean enabled, Optional<GeoZoneEntity> pickup, Optional<GeoZoneEntity> drop) {
        static final Zones OFF = new Zones(false, Optional.empty(), Optional.empty());
    }

    /** Outside-area part of the trip. */
    private record OutsideArea(Boolean dropInside, Double km, BigDecimal fee) {}

    public FareEstimateResponse estimate(FareEstimateRequest request) {
        double distanceKm = request.getDistanceKm();
        double durationMinutes = request.getDurationMinutes();
        double waitingMinutes = request.getWaitingMinutes() != null ? request.getWaitingMinutes() : 0.0;
        String vehicleType = VehicleTypeCodes.normalize(request.getVehicleType());
        String tenantId = TenantAccess.stamp();
        Instant now = clock.instant();

        // 1. city
        CityContext city = cityResolver.resolve(request.getCityCode(), request.getPickupLat(), request.getPickupLng(), tenantId);
        String cityCode = city.cityCode();

        // 2. rate card of the city
        FareConfigEntity config = loadActiveConfig(tenantId, cityCode);
        Zones zones = zones(request, vehicleType, tenantId, cityCode);
        // 3. pickup-zone override
        Rates rates = applyZoneOverride(cardRates(config, vehicleType), zones.pickup());

        // 4. distance / time / waiting
        BigDecimal distanceCharge = rates.perKmRate().multiply(BigDecimal.valueOf(distanceKm));
        BigDecimal timeCharge = rates.perMinuteRate().multiply(BigDecimal.valueOf(durationMinutes));
        BigDecimal waitingChargeAmount = rates.waitingChargePerMin().multiply(BigDecimal.valueOf(waitingMinutes));
        BigDecimal subtotalBeforeNight = rates.baseFare().add(distanceCharge).add(timeCharge).add(waitingChargeAmount);

        // 5. night charge in the city's window and time zone
        BigDecimal nightChargeAmount = isNight(city, tenantId, now)
                ? subtotalBeforeNight.multiply(BigDecimal.valueOf(rates.nightChargePct())).divide(PricingConstants.HUNDRED, MathContext.DECIMAL64)
                : BigDecimal.ZERO;
        BigDecimal subtotal = subtotalBeforeNight.add(nightChargeAmount);

        // 6. surge = max(rate card, pickup-zone manual surge)
        double cardSurge = surgeService.computeMultiplier(
                config != null ? config.getSurgeSettings() : null,
                request.getNearbyDriverCount(), request.getPendingRideRequestCount());
        double surgeMultiplier = Math.max(cardSurge, zoneSurge(zones.pickup(), now));
        BigDecimal surged = subtotal.multiply(BigDecimal.valueOf(surgeMultiplier));
        BigDecimal surgeAmount = surged.subtract(subtotal);

        // 7. fees (not surged)
        BigDecimal zonePickupFee = zones.pickup().map(GeoZoneEntity::getPickupFee).orElse(BigDecimal.ZERO);
        BigDecimal zoneDropFee = zones.drop().map(GeoZoneEntity::getDropFee).orElse(BigDecimal.ZERO);
        OutsideArea outside = outsideArea(request, city, tenantId);
        BigDecimal fees = zonePickupFee.add(zoneDropFee).add(outside.fee());

        // 8. minimum fare
        BigDecimal preDiscountTotal = surged.add(fees).max(rates.minimumFare());

        boolean pickupAllowed = zones.pickup().map(GeoZoneEntity::allowsPickup).orElse(true);

        String quoteToken = null;
        Long quoteExpiresAt = null;
        if (request.getPickupLat() != null && request.getPickupLng() != null) {
            quoteToken = fareQuoteService.issue(vehicleType, distanceKm, round2(preDiscountTotal),
                    surgeMultiplier, request.getPickupLat(), request.getPickupLng(),
                    new FareQuoteService.QuoteExtras(cityCode, round2(zonePickupFee), round2(zoneDropFee),
                            round2(outside.fee())));
            quoteExpiresAt = clock.millis(); // caller can re-derive TTL from app.fare-quote.ttl-minutes
        }

        // Every amount of the estimate is in the rate card's currency, else the configured one.
        String currency = fareCurrency(config, vehicleType);
        return FareEstimateResponse.builder()
                .vehicleType(VehicleTypeCodes.displayName(vehicleType))
                .distanceKm(distanceKm)
                .durationMinutes(durationMinutes)
                .baseFare(money(rates.baseFare(), currency))
                .distanceCharge(money(distanceCharge, currency))
                .timeCharge(money(timeCharge, currency))
                .nightChargeAmount(money(nightChargeAmount, currency))
                .waitingChargeAmount(money(waitingChargeAmount, currency))
                .subtotal(money(subtotal, currency))
                .surgeMultiplier(surgeMultiplier)
                .surgeAmount(money(surgeAmount, currency))
                .discountAmount(money(BigDecimal.ZERO, currency))
                .minimumFare(money(rates.minimumFare(), currency))
                .total(money(preDiscountTotal, currency))
                .quoteToken(quoteToken)
                .quoteExpiresAtEpochMillis(quoteExpiresAt)
                .cityCode(cityCode)
                .serviceable(city.serviceable())
                .pickupAllowed(pickupAllowed)
                .dropInsideArea(outside.dropInside())
                .pickupZoneId(zones.pickup().map(GeoZoneEntity::getId).orElse(null))
                .pickupZoneName(zones.pickup().map(GeoZoneEntity::getName).orElse(null))
                .pickupZoneType(zones.pickup().map(z -> z.getZoneType().name()).orElse(null))
                .dropZoneId(zones.drop().map(GeoZoneEntity::getId).orElse(null))
                .dropZoneName(zones.drop().map(GeoZoneEntity::getName).orElse(null))
                .dropZoneType(zones.drop().map(z -> z.getZoneType().name()).orElse(null))
                .zonePickupFee(money(zonePickupFee, currency))
                .zoneDropFee(money(zoneDropFee, currency))
                .outsideAreaKm(outside.km())
                .outsideAreaFee(money(outside.fee(), currency))
                .longPickupFeeMax(Money.ofNullable(longPickupFeeService.maxFeeShown(cityCode, tenantId), currency))
                .fareConfigCityCode(config != null ? config.getCityCode() : null)
                .build();
    }

    /**
     * The waiting charge per minute for a city and vehicle type, from the same rate card the estimate uses (city card,
     * else default card, own organization before shared, else the built-in fallback rates). Read by Rider_RideService
     * when the driver arrives at pickup; the ride keeps it as a snapshot, so a later card change never re-prices a
     * waiting ride.
     *
     * @param cityCode    the ride's city, may be null (default card)
     * @param vehicleType the ride's vehicle type, any legacy spelling ("Cab Economy")
     * @throws IllegalArgumentException (400) for a missing vehicle type, or one with no rate card line and no built-in
     *         rate, exactly as the estimate refuses it
     */
    public WaitingRateResponse waitingRate(String cityCode, String vehicleType) {
        String city = CityResolver.normalize(cityCode);
        String type = VehicleTypeCodes.normalize(vehicleType);
        if (type == null) {
            throw new IllegalArgumentException("vehicleType is required");
        }
        FareConfigEntity config = loadActiveConfig(TenantAccess.stamp(), city);
        BigDecimal rate = cardRates(config, type).waitingChargePerMin();
        BigDecimal scaled = (rate == null ? BigDecimal.ZERO : rate.max(BigDecimal.ZERO))
                .setScale(PricingConstants.RATE_SCALE, RoundingMode.HALF_UP);
        return new WaitingRateResponse(scaled, config != null ? config.getCityCode() : null, type);
    }

    /** Rates of the card for the vehicle type, else the built-in fallback rates. */
    private static Rates cardRates(FareConfigEntity config, String vehicleType) {
        VehicleRateEmbeddable rate = rateFromConfig(config, vehicleType);
        if (rate != null) {
            return new Rates(rate.getBaseFare(), rate.getPerKmRate(), rate.getPerMinuteRate(), rate.getMinimumFare(),
                    rate.getNightChargePct(), rate.getWaitingChargePerMin());
        }
        FallbackRate fb = FALLBACK_RATES.get(vehicleType);
        if (fb == null) throw new IllegalArgumentException("Unknown vehicle type: " + vehicleType);
        return new Rates(fb.baseFare(), fb.perKmRate(), fb.perMinuteRate(), fb.minimumFare(), fb.nightChargePct(),
                fb.waitingChargePerMin());
    }

    /**
     * The pickup zone's overrides: a base fare above 0 replaces the card's base fare (0 is the column default and
     * means "no override"), a per-km override replaces the per-km rate.
     */
    private static Rates applyZoneOverride(Rates rates, Optional<GeoZoneEntity> pickupZone) {
        if (pickupZone.isEmpty()) {
            return rates;
        }
        GeoZoneEntity zone = pickupZone.get();
        BigDecimal baseFare = zone.getBaseFareOverride() != null && zone.getBaseFareOverride().signum() > 0
                ? zone.getBaseFareOverride() : rates.baseFare();
        BigDecimal perKm = zone.getPerKmOverride() != null ? zone.getPerKmOverride() : rates.perKmRate();
        return new Rates(baseFare, perKm, rates.perMinuteRate(), rates.minimumFare(), rates.nightChargePct(),
                rates.waitingChargePerMin());
    }

    /** Pickup and drop zones, when zones are on for the city; a zone lookup failure prices without zones. */
    private Zones zones(FareEstimateRequest request, String vehicleType, String tenantId, String cityCode) {
        if (!settings.zonesEnabled(cityCode, tenantId)) {
            return Zones.OFF;
        }
        try {
            List<GeoZoneEntity> cityZones = geoZoneCatalog.activeZones(tenantId, cityCode);
            return new Zones(true,
                    GeoZoneMatcher.match(cityZones, request.getPickupLat(), request.getPickupLng(), vehicleType),
                    GeoZoneMatcher.match(cityZones, request.getDropLat(), request.getDropLng(), vehicleType));
        } catch (RuntimeException e) {
            log.warn("Could not load geo zones, pricing without zones: {}", e.getMessage());
            return Zones.OFF;
        }
    }

    /** The pickup zone's manual surge when set and not expired, else 1.0. */
    private static double zoneSurge(Optional<GeoZoneEntity> pickupZone, Instant now) {
        return pickupZone.filter(z -> z.hasActiveSurge(now))
                .map(z -> z.getSurgeMultiplier().doubleValue())
                .orElse(1.0);
    }

    /** True when it is night in the city (its window, its time zone; the server's zone when the city is unknown). */
    private boolean isNight(CityContext city, String tenantId, Instant now) {
        LocalTime start = settings.nightStart(city.cityCode(), tenantId);
        LocalTime end = settings.nightEnd(city.cityCode(), tenantId);
        return NightWindow.contains(now.atZone(zoneOf(city.area())).toLocalTime(), start, end);
    }

    private static ZoneId zoneOf(ServiceArea area) {
        if (area != null && area.timezone() != null && !area.timezone().isBlank()) {
            try {
                return ZoneId.of(area.timezone().trim());
            } catch (DateTimeException e) {
                log.warn("City {} has an invalid time zone {}; using the server's", area.code(), area.timezone());
            }
        }
        return ZoneId.systemDefault();
    }

    /** Drop inside the pickup city or not, its distance outside, and the outside-area fee when the policy charges it. */
    private OutsideArea outsideArea(FareEstimateRequest request, CityContext city, String tenantId) {
        if (!city.hasArea() || request.getDropLat() == null || request.getDropLng() == null) {
            return new OutsideArea(null, null, BigDecimal.ZERO);
        }
        ServiceArea area = city.area();
        boolean inside = area.contains(request.getDropLat(), request.getDropLng());
        double km = inside ? 0.0 : area.distanceOutsideKm(request.getDropLat(), request.getDropLng());
        BigDecimal fee = BigDecimal.ZERO;
        if (!inside && km > 0 && settings.dropOutsideArea(city.cityCode(), tenantId) == DropOutsideAreaPolicy.ALLOW_WITH_FEE) {
            fee = settings.outsideAreaPerKmFee(city.cityCode(), tenantId).multiply(BigDecimal.valueOf(km));
        }
        return new OutsideArea(inside, Math.round(km * 1000.0) / 1000.0, fee);
    }

    /** The currency of the card's line for {@code vehicleType}, else the configured currency. */
    private String fareCurrency(FareConfigEntity config, String vehicleType) {
        VehicleRateEmbeddable line = rateFromConfig(config, vehicleType);
        return AmountCurrency.firstSet(line == null ? null : line.getBaseFareCurrency(), moneyProperties.getCurrency());
    }

    /** {@code amount} rounded like every fare line ({@link #round2}) as {@code {code, value}}. */
    private static Money money(BigDecimal amount, String currency) {
        return Money.ofNullable(round2(amount), currency);
    }

    private static VehicleRateEmbeddable rateFromConfig(FareConfigEntity config, String vehicleType) {
        if (config == null || config.getVehicleRates() == null || vehicleType == null) return null;
        return config.getVehicleRates().get(vehicleType);
    }

    /** The caller's organization's active default configuration (its own, else the shared one), cached for a few seconds. */
    public FareConfigEntity loadActiveConfig() {
        return loadActiveConfig(TenantAccess.stamp(), null);
    }

    /**
     * The card that prices fares in {@code cityCode} for the organization (city card, else default card, own before
     * shared), cached per organization and city; null when none is active or the database cannot be read.
     */
    public FareConfigEntity loadActiveConfig(String tenantId, String cityCode) {
        try {
            return fareConfigCache.get(tenantId, cityCode,
                    () -> cityCode == null ? fareConfigRepository.findActiveFor(tenantId)
                            : fareConfigRepository.findActiveFor(tenantId, cityCode)).orElse(null);
        } catch (Exception e) {
            log.warn("Could not load fare config from DB, using fallback rates: {}", e.getMessage());
            return null;
        }
    }

    private static BigDecimal round2(BigDecimal value) {
        return value.setScale(PricingConstants.MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
