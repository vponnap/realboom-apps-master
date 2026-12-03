package com.railcab.train.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings for validating the bearer tokens issued by Rider_UAM, and for signing the one-time
 * return links handed to the IRCTC web view.
 *
 * <p>{@code jwtSecret} must equal UAM's {@code railcab.uam.auth.jwt-secret}. There is no default on
 * purpose: the service must fail to start when it is missing (see {@code application.properties}).
 *
 * @param jwtSecret      HMAC secret shared with Rider_UAM (min 32 bytes)
 * @param callbackSecret HMAC secret used to sign the per-booking return link given to IRCTC; separate
 *                       from {@code jwtSecret} so a leaked link signature never helps forge a token
 */
@ConfigurationProperties(prefix = "railcab.train.auth")
public record TrainSecurityProperties(String jwtSecret, String callbackSecret) {
}
