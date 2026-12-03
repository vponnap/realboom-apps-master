package com.railcab.train.traveluser.dto;

/**
 * A saved passenger as returned to the apps (snake_case names are kept from the original API).
 *
 * @param id                    id
 * @param user_id               owner's UAM user id
 * @param full_name             name
 * @param age                   age
 * @param gender                M, F or T
 * @param berth_preference      berth preference
 * @param nationality           nationality
 * @param passenger_food_choice food code
 * @param bedroll_choice        bedroll flag
 * @param child_berth_flag      child berth flag
 * @param created_at            ISO timestamp
 * @param updated_at            ISO timestamp
 */
public record TravelUserItem(
        Long id,
        String user_id,
        String full_name,
        Integer age,
        String gender,
        String berth_preference,
        String nationality,
        String passenger_food_choice,
        boolean bedroll_choice,
        boolean child_berth_flag,
        String created_at,
        String updated_at) {
}
