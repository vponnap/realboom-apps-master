package com.railcab.franchise.domain;

import java.time.Duration;
import java.util.List;

/**
 * How franchise codes look, which roles franchise people get, the currency fees are recorded in and where plans may be set.
 *
 * @param prefix    the fixed first part of a code, for example {@code RBM}
 * @param digits    width of the zero-padded running number
 * @param ownerRole role code given to a franchise owner
 * @param agentRole role code given to an agent
 * @param currency  ISO currency code of franchise fees when none is given, for example {@code INR}
 * @param countries ISO 3166-1 alpha-2 codes of the countries a franchise plan may be set for; empty means any country
 * @param portalUrl the http(s) address of the sign-in page the welcome message links to
 * @param reservationTtl how long a place reserved for an agent whose login is still being made counts against the limit
 */
public record FranchiseSettings(String prefix, int digits, String ownerRole, String agentRole, String currency,
                                List<String> countries, String portalUrl, Duration reservationTtl) {

    /** Default time a reserved place is held. */
    public static final Duration DEFAULT_RESERVATION_TTL = Duration.ofMinutes(15);

    /** Settings with the default reservation time. */
    public FranchiseSettings(String prefix, int digits, String ownerRole, String agentRole, String currency, List<String> countries, String portalUrl) {
        this(prefix, digits, ownerRole, agentRole, currency, countries, portalUrl, DEFAULT_RESERVATION_TTL);
    }

    /** Settings that allow plans for any country, with a placeholder sign-in page address (tests). */
    public FranchiseSettings(String prefix, int digits, String ownerRole, String agentRole, String currency) {
        this(prefix, digits, ownerRole, agentRole, currency, List.of(), "https://ops.example.com");
    }
}
