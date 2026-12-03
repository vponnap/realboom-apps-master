package com.rider.customerservice.customer.dto;

import com.railcab.phone.validation.ValidPhone;

import java.util.List;

/**
 * Ported field-for-field from Rider_BookingsAPI's customer/dto/UpdateCustomerProfileRequest.java,
 * minus `userId` (identity now comes from the {customerId} path variable, matching every
 * other extracted service's REST shape) and with no wallet-related field.
 */
public record UpdateCustomerProfileRequest(
        String name,
        String email,
        String city,
        @ValidPhone String phoneNumber,
        String preferredPaymentMethod,
        Boolean notificationsEnabled,
        List<String> ridePreferences,
        @ValidPhone String alternatePhone,
        String gender,
        String dateOfBirth
) {
}
