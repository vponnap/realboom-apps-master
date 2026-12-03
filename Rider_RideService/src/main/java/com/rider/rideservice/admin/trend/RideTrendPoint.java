package com.rider.rideservice.admin.trend;

import com.rider.rideservice.shared.Money;

/**
 * One day of the admin rides trend, as served.
 *
 * @param day       ISO date (yyyy-MM-dd), in the legacy business zone
 * @param requested rides created that day
 * @param completed rides that finished
 * @param cancelled rides cancelled, expired or without a driver
 * @param revenue   fare of the completed rides, {code, value}
 */
public record RideTrendPoint(String day, long requested, long completed, long cancelled, Money revenue) {
}
