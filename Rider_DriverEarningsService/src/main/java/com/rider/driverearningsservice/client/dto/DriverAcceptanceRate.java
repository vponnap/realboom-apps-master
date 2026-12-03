package com.rider.driverearningsservice.client.dto;

/** Mirrors Rider_DispatchService's AcceptanceRateResponse — a 0-1 Redis-backed EMA. */
public record DriverAcceptanceRate(String driverId, double acceptanceRate) {
}
