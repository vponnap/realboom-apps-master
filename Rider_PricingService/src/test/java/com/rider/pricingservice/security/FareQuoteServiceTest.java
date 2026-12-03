package com.rider.pricingservice.security;

import com.rider.pricingservice.config.PricingSettings;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Fare quote tokens: round trip, tamper/expiry/mismatch rejection and the one-time-use guard. */
class FareQuoteServiceTest {

    private FareQuoteProperties props;
    private FareQuoteService service;

    @BeforeEach
    void setUp() {
        props = new FareQuoteProperties();
        service = new FareQuoteService(props, new PricingSettings(props));
    }

    private String token() {
        return service.issue("BIKE", 8.5, new BigDecimal("123.456"), 1.5, 17.49, 78.39);
    }

    @Test
    void issuedTokenVerifiesAndReturnsTheQuotedValues() {
        Optional<FareQuoteService.FareQuote> quote = service.verify(token(), "bike", 17.4905, 78.3905);

        assertThat(quote).isPresent();
        assertThat(quote.get().distanceKm()).isEqualTo(8.5);
        assertThat(quote.get().fareAmount()).isEqualByComparingTo("123.46");
        assertThat(quote.get().surgeMultiplier()).isEqualTo(1.5);
    }

    @Test
    void tokenCanOnlyBeUsedOnce() {
        String token = token();

        assertThat(service.verify(token, "BIKE", 17.49, 78.39)).isPresent();
        assertThat(service.verify(token, "BIKE", 17.49, 78.39)).isEmpty();
    }

    @Test
    void blankOrNullTokenIsRejected() {
        assertThat(service.verify(null, "BIKE", 17.49, 78.39)).isEmpty();
        assertThat(service.verify("  ", "BIKE", 17.49, 78.39)).isEmpty();
    }

    @Test
    void garbageTokenIsRejected() {
        assertThat(service.verify("not-a-jwt", "BIKE", 17.49, 78.39)).isEmpty();
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        FareQuoteProperties other = new FareQuoteProperties();
        other.setSecret("another-signing-key-that-is-long-enough-for-hs256-use");
        String forged = new FareQuoteService(other, new PricingSettings(other))
                .issue("BIKE", 1, BigDecimal.TEN, 1, 17.49, 78.39);

        assertThat(service.verify(forged, "BIKE", 17.49, 78.39)).isEmpty();
    }

    @Test
    void expiredTokenIsRejected() {
        props.setTtlMinutes(-5);

        assertThat(service.verify(token(), "BIKE", 17.49, 78.39)).isEmpty();
    }

    @Test
    void vehicleTypeMismatchOrMissingIsRejected() {
        assertThat(service.verify(token(), "AUTO", 17.49, 78.39)).isEmpty();
        assertThat(service.verify(token(), null, 17.49, 78.39)).isEmpty();
    }

    @Test
    void pickupDriftOrMissingCoordinatesAreRejected() {
        assertThat(service.verify(token(), "BIKE", 17.50, 78.39)).isEmpty();
        assertThat(service.verify(token(), "BIKE", 17.49, 78.40)).isEmpty();
        assertThat(service.verify(token(), "BIKE", null, 78.39)).isEmpty();
        assertThat(service.verify(token(), "BIKE", 17.49, null)).isEmpty();
    }

    @Test
    void tokenMissingPickupOrFareClaimsIsRejected() {
        SecretKey key = Keys.hmacShaKeyFor(props.getSecret().getBytes(StandardCharsets.UTF_8));
        String noPickup = Jwts.builder().id(UUID.randomUUID().toString())
                .claim(TenantConstants.CLAIM_VEHICLE_TYPE, "BIKE")
                .expiration(new Date(System.currentTimeMillis() + 60_000)).signWith(key).compact();
        String noFare = Jwts.builder().id(UUID.randomUUID().toString())
                .claim(TenantConstants.CLAIM_VEHICLE_TYPE, "BIKE")
                .claim(TenantConstants.CLAIM_PICKUP_LAT, 17.49)
                .claim(TenantConstants.CLAIM_PICKUP_LNG, 78.39)
                .expiration(new Date(System.currentTimeMillis() + 60_000)).signWith(key).compact();

        assertThat(service.verify(noPickup, "BIKE", 17.49, 78.39)).isEmpty();
        assertThat(service.verify(noFare, "BIKE", 17.49, 78.39)).isEmpty();
    }

    @Test
    void wholeNumberClaimsRoundTripWithoutClassCastErrors() {
        String t = service.issue("BIKE", 5.0, new BigDecimal("100"), 1.0, 17.0, 78.0);

        Optional<FareQuoteService.FareQuote> quote = service.verify(t, "BIKE", 17.0, 78.0);

        assertThat(quote).isPresent();
        assertThat(quote.get().fareAmount()).isEqualByComparingTo("100.00");
    }
}
