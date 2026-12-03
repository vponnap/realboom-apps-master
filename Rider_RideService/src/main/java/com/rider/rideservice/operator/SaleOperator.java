package com.rider.rideservice.operator;

import java.util.Objects;

/**
 * The operator of a ride, fixed when the ride is booked and never looked up again, so a later change of the organization's
 * model or of the franchise covering the city never moves a booked ride to another operator.
 *
 * @param type ORGANIZATION or FRANCHISE
 * @param id   the organization id or the franchise id
 */
public record SaleOperator(OperatorType type, String id) {

    public SaleOperator {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(id, "id");
    }

    public static SaleOperator organization(String tenantId) {
        return new SaleOperator(OperatorType.ORGANIZATION, tenantId);
    }

    public static SaleOperator franchise(String franchiseId) {
        return new SaleOperator(OperatorType.FRANCHISE, franchiseId);
    }
}
