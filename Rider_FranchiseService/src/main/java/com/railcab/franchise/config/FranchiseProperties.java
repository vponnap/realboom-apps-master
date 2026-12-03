package com.railcab.franchise.config;

import java.time.Duration;
import java.util.Currency;
import java.util.List;
import java.util.Locale;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import com.railcab.franchise.domain.FranchiseSettings;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Franchise settings ({@code franchise.*}). The plans (agent places and fee per application, country, state and city) are
 * not settings: administrators keep them in the Franchise plans screen.
 *
 * @param prefix    the fixed first part of a franchise code, for example {@code RBM} gives {@code RBM-00001}
 * @param digits    width of the running number in a code
 * @param ownerRole role code given to a franchise owner; created in UAM when it does not exist
 * @param agentRole role code given to an agent; created in UAM when it does not exist
 * @param currency  ISO currency code franchise fees are recorded in when a plan or request names none
 * @param countries ISO 3166-1 alpha-2 codes of the countries plans may be set for (India by default); leave empty for any country
 * @param portalUrl the http(s) address of the sign-in page the owners and agents are sent to in their welcome message
 * @param reservationTtl how long a place reserved for an agent whose login is being made counts against the limit (default 15 minutes)
 */
@Validated
@ConfigurationProperties(prefix = "franchise")
public record FranchiseProperties(
        @DefaultValue("RBM") @NotBlank String prefix,
        @DefaultValue("5") @Min(3) @Max(9) int digits,
        @DefaultValue("FRANCHISE_OWNER") @NotBlank String ownerRole,
        @DefaultValue("FRANCHISE_AGENT") @NotBlank String agentRole,
        @DefaultValue("INR") @Pattern(regexp = "^[A-Z]{3}$", message = "must be a three-letter ISO currency code") String currency,
        @DefaultValue("IN") List<@Pattern(regexp = "^[A-Za-z]{2}$", message = "must be a two-letter ISO country code") String> countries,
        @NotBlank @Pattern(regexp = "^(?i)https?://.+", message = "must be the http(s) address of the sign-in page") String portalUrl,
        @DefaultValue("15m") Duration reservationTtl) {

    /**
     * The settings the franchise feature works with.
     *
     * @throws IllegalArgumentException at start-up when the currency is not a real ISO currency, so a typo is found before the first franchise
     */
    public FranchiseSettings toSettings() {
        try {
            Currency.getInstance(currency);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("franchise.currency: " + currency + " is not an ISO currency code", e);
        }
        List<String> allowed = (countries == null ? List.<String>of() : countries).stream().map(code -> code.trim().toUpperCase(Locale.ROOT)).distinct().toList();
        return new FranchiseSettings(prefix, digits, ownerRole, agentRole, currency, allowed, portalUrl.trim(), reservationTtl == null || reservationTtl.isNegative() || reservationTtl.isZero() ? FranchiseSettings.DEFAULT_RESERVATION_TTL : reservationTtl);
    }
}
