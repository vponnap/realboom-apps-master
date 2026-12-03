package com.rider.customerservice.customer.dto;

import com.railcab.phone.validation.ValidPhone;

/** Ported from the emergencyContactName/emergencyContactPhone fields of UpdateCustomerProfileRequest. */
public record EmergencyContactRequest(
        String name,
        @ValidPhone String phone,
        Boolean notifyOnRideStart,
        Boolean notifyOnRideEnd
) {
}
