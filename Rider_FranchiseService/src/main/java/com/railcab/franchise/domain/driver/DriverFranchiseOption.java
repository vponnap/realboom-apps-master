package com.railcab.franchise.domain.driver;

/**
 * A franchise a driver can join: an ACTIVE franchise of the organization with the driver application. Its city is the nearest
 * place of a city type (CITY, MUNICIPALITY or TOWN) at or above the place the franchise covers, else that place itself; both
 * {@code cityId} and {@code cityName} are null for a franchise that covers no place.
 */
public record DriverFranchiseOption(String franchiseId, String code, String cityId, String cityName) {
}
