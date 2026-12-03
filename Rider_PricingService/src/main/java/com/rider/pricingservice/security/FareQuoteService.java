package com.rider.pricingservice.security;

import com.rider.pricingservice.config.PricingSettings;
import java.math.BigDecimal;
import java.math.RoundingMode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Signs a fare quote (distance/fare/surge at the moment /pricing/estimate was called)
 * into a short-TTL token, so a future caller (the Ride service) can charge exactly what
 * was quoted instead of recomputing fresh — closing the window where surge/rate changes
 * between estimate and booking silently change the price.
 *
 * Ported from the monolith's booking.service.FareQuoteService, with one deliberate scope
 * reduction: the monolith enforces one-time-use via Redis; this service has no Redis
 * dependency (out of scope per the extraction brief), so replay protection here is an
 * in-memory best-effort guard (per-instance, cleared on restart) rather than a distributed
 * guarantee. Signature, expiry, vehicle-type match, and pickup-coordinate tolerance are
 * still fully enforced. Revisit with a shared cache if/when this needs to be airtight
 * across multiple Pricing-service instances.
 */
@Service
@Slf4j
public class FareQuoteService {

    private final SecretKey key;
    private final PricingSettings settings;

    // tokenId -> expiryEpochMillis, for the in-memory one-time-use guard described above.
    private final Map<String, Long> usedTokenIds = new ConcurrentHashMap<>();

    public FareQuoteService(FareQuoteProperties properties, PricingSettings settings) {
        this.key = Keys.hmacShaKeyFor(properties.getSecret().getBytes(StandardCharsets.UTF_8));
        this.settings = settings;
    }

    /**
     * A verified quote. {@code fareAmount} already includes the city/zone fees, which are carried separately so the
     * caller can show (and re-check) them.
     */
    public record FareQuote(double distanceKm, BigDecimal fareAmount, double surgeMultiplier, String cityCode,
                            BigDecimal zonePickupFee, BigDecimal zoneDropFee, BigDecimal outsideAreaFee) {

        /** Quote without city or fee lines. */
        public FareQuote(double distanceKm, BigDecimal fareAmount, double surgeMultiplier) {
            this(distanceKm, fareAmount, surgeMultiplier, null, null, null, null);
        }
    }

    /**
     * City and fee lines signed into a quote next to the fare.
     *
     * @param cityCode       city the fare was priced for (null = none)
     * @param zonePickupFee  pickup-zone fee included in the fare
     * @param zoneDropFee    drop-zone fee included in the fare
     * @param outsideAreaFee outside-area fee included in the fare
     */
    public record QuoteExtras(String cityCode, BigDecimal zonePickupFee, BigDecimal zoneDropFee,
                              BigDecimal outsideAreaFee) {
        /** No city, no fees. */
        public static final QuoteExtras NONE = new QuoteExtras(null, null, null, null);
    }

    public String issue(String vehicleType, double distanceKm, BigDecimal fareAmount,
                         double surgeMultiplier, double pickupLat, double pickupLng) {
        return issue(vehicleType, distanceKm, fareAmount, surgeMultiplier, pickupLat, pickupLng, QuoteExtras.NONE);
    }

    /** Signs the quote including the city and the fee lines, so verify returns exactly the quoted total and fees. */
    public String issue(String vehicleType, double distanceKm, BigDecimal fareAmount,
                         double surgeMultiplier, double pickupLat, double pickupLng, QuoteExtras extras) {
        Date now = new Date();
        QuoteExtras lines = extras == null ? QuoteExtras.NONE : extras;
        var builder = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .claim(TenantConstants.CLAIM_VEHICLE_TYPE, vehicleType)
                .claim(TenantConstants.CLAIM_DISTANCE_KM, distanceKm)
                .claim(TenantConstants.CLAIM_FARE_AMOUNT, fareAmount)
                .claim(TenantConstants.CLAIM_SURGE_MULTIPLIER, surgeMultiplier)
                .claim(TenantConstants.CLAIM_PICKUP_LAT, pickupLat)
                .claim(TenantConstants.CLAIM_PICKUP_LNG, pickupLng);
        if (lines.cityCode() != null) {
            builder.claim(TenantConstants.CLAIM_CITY_CODE, lines.cityCode());
        }
        if (lines.zonePickupFee() != null) {
            builder.claim(TenantConstants.CLAIM_ZONE_PICKUP_FEE, lines.zonePickupFee());
        }
        if (lines.zoneDropFee() != null) {
            builder.claim(TenantConstants.CLAIM_ZONE_DROP_FEE, lines.zoneDropFee());
        }
        if (lines.outsideAreaFee() != null) {
            builder.claim(TenantConstants.CLAIM_OUTSIDE_AREA_FEE, lines.outsideAreaFee());
        }
        return builder
                .issuedAt(now)
                .expiration(new Date(now.getTime() + settings.fareQuoteTtlMinutes() * 60_000L))
                .signWith(key)
                .compact();
    }

    public Optional<FareQuote> verify(String token, String vehicleType, Double pickupLat, Double pickupLng) {
        return verify(token, vehicleType, pickupLat, pickupLng, null);
    }

    /**
     * Verifies the quote; when {@code cityCode} is given it must equal the quoted city (case-insensitive), so a quote
     * cannot be reused for a ride priced in another city.
     */
    public Optional<FareQuote> verify(String token, String vehicleType, Double pickupLat, Double pickupLng,
                                      String cityCode) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }

        Claims claims;
        try {
            claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("Fare quote token invalid or expired: {}", e.getMessage());
            return Optional.empty();
        }

        String quotedVehicleType = claims.get(TenantConstants.CLAIM_VEHICLE_TYPE, String.class);
        if (vehicleType == null || !vehicleType.equalsIgnoreCase(quotedVehicleType)) {
            log.debug("Fare quote vehicleType mismatch: quoted={}, requested={}", quotedVehicleType, vehicleType);
            return Optional.empty();
        }

        Double quotedLat = numberClaim(claims, TenantConstants.CLAIM_PICKUP_LAT);
        Double quotedLng = numberClaim(claims, TenantConstants.CLAIM_PICKUP_LNG);
        if (pickupLat == null || pickupLng == null || quotedLat == null || quotedLng == null
                || Math.abs(pickupLat - quotedLat) > TenantConstants.COORDINATE_TOLERANCE_DEGREES
                || Math.abs(pickupLng - quotedLng) > TenantConstants.COORDINATE_TOLERANCE_DEGREES) {
            log.debug("Fare quote pickup location drifted too far from the quoted point");
            return Optional.empty();
        }

        String quotedCity = claims.get(TenantConstants.CLAIM_CITY_CODE, String.class);
        if (cityCode != null && !cityCode.isBlank() && !cityCode.trim().equalsIgnoreCase(quotedCity)) {
            log.debug("Fare quote city mismatch: quoted={}, requested={}", quotedCity, cityCode);
            return Optional.empty();
        }

        long remainingMs = claims.getExpiration().getTime() - System.currentTimeMillis();
        if (remainingMs <= 0) {
            return Optional.empty();
        }

        cleanupExpired();
        Long existing = usedTokenIds.putIfAbsent(claims.getId(), claims.getExpiration().getTime());
        if (existing != null) {
            log.debug("Fare quote token already used: {}", claims.getId());
            return Optional.empty();
        }

        Double distanceKm = numberClaim(claims, TenantConstants.CLAIM_DISTANCE_KM);
        BigDecimal fareAmount = moneyClaim(claims, TenantConstants.CLAIM_FARE_AMOUNT);
        Double surgeMultiplier = numberClaim(claims, TenantConstants.CLAIM_SURGE_MULTIPLIER);
        if (distanceKm == null || fareAmount == null || surgeMultiplier == null) {
            return Optional.empty();
        }
        return Optional.of(new FareQuote(distanceKm, fareAmount, surgeMultiplier, quotedCity,
                moneyClaim(claims, TenantConstants.CLAIM_ZONE_PICKUP_FEE),
                moneyClaim(claims, TenantConstants.CLAIM_ZONE_DROP_FEE),
                moneyClaim(claims, TenantConstants.CLAIM_OUTSIDE_AREA_FEE)));
    }

    private void cleanupExpired() {
        long now = System.currentTimeMillis();
        usedTokenIds.values().removeIf(expiry -> expiry <= now);
    }

    // JJWT/Jackson round-trips a whole-number double as an Integer/Long, so forcing
    // Double.class on the raw claim can throw a ClassCastException — going through
    // Number first avoids that.
    // Money claim: read through the number's text form so the value stays exact, and round to 2 decimals.
    private static BigDecimal moneyClaim(Claims claims, String key) {
        Number value = claims.get(key, Number.class);
        return value == null ? null : new BigDecimal(value.toString()).setScale(2, RoundingMode.HALF_UP);
    }

    private static Double numberClaim(Claims claims, String key) {
        Number value = claims.get(key, Number.class);
        return value == null ? null : value.doubleValue();
    }
}
