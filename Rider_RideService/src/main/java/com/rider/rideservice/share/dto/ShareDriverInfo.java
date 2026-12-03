package com.rider.rideservice.share.dto;

import com.rider.rideservice.client.dto.DriverSummary;

/**
 * The driver details the public tracking page may show (no phone number), cached per driver for a few minutes.
 *
 * @param firstName first word of the driver's name
 */
public record ShareDriverInfo(String firstName, String photoUrl, String vehicleModel, String vehicleNumber,
                              String vehicleType) {

    /** Strips a Dispatch driver summary down to the publicly shown fields. */
    public static ShareDriverInfo from(DriverSummary summary) {
        return new ShareDriverInfo(firstWord(summary.name()), summary.profileImageUrl(), summary.vehicleModel(),
                summary.vehicleNumber(), summary.vehicleType());
    }

    static String firstWord(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        return name.trim().split("\\s+")[0];
    }
}
