package com.rider.customerservice.rating.customerrating.adapter.in;

/** HTTP paths of the "driver rates the customer" API (under {@code /api/v1/customer}). */
public final class CustomerRatingApiConstants {

    /** {@code POST}: the driver of a finished ride rates its customer. */
    public static final String CUSTOMER_RATING_PATH = "/rides/{rideId}/customer-rating";

    private CustomerRatingApiConstants() {
    }
}
