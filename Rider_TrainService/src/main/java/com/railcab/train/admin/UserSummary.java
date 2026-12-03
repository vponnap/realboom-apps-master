package com.railcab.train.admin;

/**
 * The few user details an admin row shows next to a booking, account or passenger.
 *
 * @param userId the UAM user id
 * @param name   display name, may be null
 * @param phone  phone number, may be null
 * @param email  email address, may be null
 */
public record UserSummary(String userId, String name, String phone, String email) {
}
