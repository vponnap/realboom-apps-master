package com.railcab.train.admin.traveluser.dto;

/** A saved passenger as the admin list shows it, with the owner's name and phone when known. */
public record TravelUserAdminItem(Long id, String userId, String ownerName, String ownerPhone, String fullName,
                                  Integer age, String gender, String berthPreference, String nationality,
                                  String passengerFoodChoice, boolean passengerBedrollChoice, boolean childBerthFlag,
                                  String createdAt, String updatedAt) {
}
