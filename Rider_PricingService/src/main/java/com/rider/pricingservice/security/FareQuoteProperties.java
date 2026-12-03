package com.rider.pricingservice.security;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Ported from the monolith's booking.service.FareQuoteProperties. */
@Data
@Component
@ConfigurationProperties(prefix = "app.fare-quote")
public class FareQuoteProperties {
    private String secret = "rider-fare-quote-signing-key-change-in-production-min-256bit";
    private long ttlMinutes = 10;
}
