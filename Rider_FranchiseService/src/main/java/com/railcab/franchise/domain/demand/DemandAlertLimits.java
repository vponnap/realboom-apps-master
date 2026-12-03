package com.railcab.franchise.domain.demand;

/**
 * How much one demand alert run does: at most {@code maxOrganizations} organizations, and at most {@code maxPlaces} places per
 * organization (the rest are reported in the next run).
 */
public record DemandAlertLimits(int maxOrganizations, int maxPlaces) {
}
