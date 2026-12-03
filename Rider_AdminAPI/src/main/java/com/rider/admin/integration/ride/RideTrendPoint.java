package com.rider.admin.integration.ride;

import com.rider.admin.shared.money.Money;

/**
 * One day of RideService's daily ride trend ({@code GET /api/v1/internal/admin/rides/trend}).
 *
 * @param day       ISO date (yyyy-MM-dd) in the business zone
 * @param requested rides created that day
 * @param completed rides that finished
 * @param cancelled rides cancelled, expired or without a driver
 * @param revenue   fare of the completed rides, {code, value}
 */
public record RideTrendPoint(String day, long requested, long completed, long cancelled, Money revenue) {
}
