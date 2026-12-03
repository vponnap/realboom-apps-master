package com.rider.rideservice.operator;

/**
 * The details of a {@code RIDE_AREA_NOT_SERVED} refusal, so the customer app can offer "Ask for service here"
 * ({@code POST /api/v1/franchise/demand-votes} with this place and application).
 *
 * @param locationId      the pickup city's place, null when the city is not linked to one (the app then offers no vote)
 * @param applicationCode the ride application
 * @param cityCode        the pickup city, null when the pickup is in no city
 */
public record AreaNotServed(String locationId, String applicationCode, String cityCode) {
}
