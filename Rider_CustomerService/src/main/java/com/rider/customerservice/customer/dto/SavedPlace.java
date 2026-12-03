package com.rider.customerservice.customer.dto;

/**
 * Shape ported from Rider_BookingsAPI's SaveCustomerPlaceRequest / the Map<String,String>
 * saved-place entries CustomerController built by hand (label/address/landmark/latitude/
 * longitude kept as strings exactly as the monolith stored them in savedPlacesJson).
 */
public record SavedPlace(
        String label,
        String address,
        String landmark,
        String latitude,
        String longitude
) {
}
