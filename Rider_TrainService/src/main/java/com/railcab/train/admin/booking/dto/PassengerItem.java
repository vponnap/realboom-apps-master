package com.railcab.train.admin.booking.dto;

/** One passenger of a booking as the admin detail screen shows it. */
public record PassengerItem(String name, int age, String gender, String berth, String seat, String status,
                            String idType, String idNumber) {
}
