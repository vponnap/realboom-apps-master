package com.rider.locationservice.location.repository;

/**
 * One accepted ping, ready to store.
 *
 * @param latitude          the filtered latitude (stored as the position, and as the anchor when {@code storeFilterAnchor})
 * @param longitude         the filtered longitude
 * @param timestampMs       the ping's own timestamp (device time, or server time when the app sent none)
 * @param tenantId          the organization the ping was reported in; null or blank for none
 * @param storeFilterAnchor whether the GPS filter ran and its anchor must move to this position
 * @param receivedAtMs      server time the ping arrived, used as the heartbeat score
 */
public record DriverPingWrite(String driverId, double latitude, double longitude, long timestampMs, String tenantId,
                              boolean storeFilterAnchor, long receivedAtMs) {
}
