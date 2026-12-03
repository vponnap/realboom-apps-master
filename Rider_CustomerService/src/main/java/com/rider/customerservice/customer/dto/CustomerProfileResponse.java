package com.rider.customerservice.customer.dto;

import java.util.List;
import java.util.Map;

/**
 * Ported field-for-field from Rider_BookingsAPI's customer/dto/CustomerProfileResponse.java,
 * minus `walletBalance` (Rider_PaymentService owns that now — see CustomerEntity javadoc)
 * and `profileImage` (profile-image upload/storage is out of scope for this pass — see README).
 */
public record CustomerProfileResponse(
        String customerId,
        String name,
        String phoneNumber,
        String email,
        String city,
        String preferredPaymentMethod,
        String emergencyContactName,
        String emergencyContactPhone,
        Boolean notifyOnRideStart,
        Boolean notifyOnRideEnd,
        Boolean notificationsEnabled,
        Boolean loginAlerts,
        Boolean personalizedOffers,
        Boolean usageAnalytics,
        Boolean locationHistory,
        List<Map<String, String>> savedPlaces,
        List<String> ridePreferences,
        String onboardingStatus,
        String alternatePhone,
        String gender,
        String dateOfBirth
) {
}
