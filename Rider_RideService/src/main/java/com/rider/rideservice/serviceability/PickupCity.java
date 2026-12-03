package com.rider.rideservice.serviceability;

import com.railcab.configclient.city.CityLookup;
import com.rider.rideservice.operator.SaleOperator;

/**
 * The outcome of the serviceability check at booking: the pickup city (null unless the point is in a city), how the
 * lookup ended, whether the city's {@code ride.serviceability.enforce} is on, which later checks (the Pricing
 * pickup restriction) reuse, and who operates the ride.
 *
 * @param cityCode code of the city containing the pickup point, null when OUTSIDE or UNKNOWN
 * @param status   FOUND, OUTSIDE or UNKNOWN (Config unreachable, never a reason to refuse)
 * @param enforced whether refusals apply to this booking (always false for UNKNOWN)
 * @param operator the organization or franchise operating the ride, null when not decided (operator choice off, or no
 *                 organization)
 */
public record PickupCity(String cityCode, CityLookup.Status status, boolean enforced, SaleOperator operator) {

    /** A pickup city whose operator is not decided. */
    public PickupCity(String cityCode, CityLookup.Status status, boolean enforced) {
        this(cityCode, status, enforced, null);
    }

    /** No city could be resolved (no locator or Config unreachable): nothing is refused. */
    public static PickupCity unknown() {
        return new PickupCity(null, CityLookup.Status.UNKNOWN, false);
    }

    /** The same city with its operator. */
    public PickupCity withOperator(SaleOperator saleOperator) {
        return new PickupCity(cityCode, status, enforced, saleOperator);
    }
}
