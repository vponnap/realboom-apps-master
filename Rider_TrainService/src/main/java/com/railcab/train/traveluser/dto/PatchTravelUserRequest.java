package com.railcab.train.traveluser.dto;

import com.railcab.train.traveluser.TravelUserConstants;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Partial update of a saved passenger: only non-null fields change.
 *
 * @param fullName               new name
 * @param age                    new age
 * @param gender                 new gender code
 * @param berthPreference        new berth preference
 * @param nationality            new nationality
 * @param passengerFoodChoice    new food code
 * @param passengerBedrollChoice new bedroll flag
 * @param childBerthFlag         new child berth flag
 */
public record PatchTravelUserRequest(
        @Size(min = TravelUserConstants.MIN_NAME_LENGTH, max = TravelUserConstants.MAX_NAME_LENGTH) String fullName,
        @Min(0) @Max(TravelUserConstants.MAX_AGE) Integer age,
        @Pattern(regexp = TravelUserConstants.GENDER_PATTERN, message = "gender must be M (Male), F (Female), or T (Transgender)") String gender,
        @Size(max = 50) String berthPreference,
        @Size(max = 100) String nationality,
        @Pattern(regexp = TravelUserConstants.FOOD_PATTERN, message = "passengerFoodChoice must be V (Veg), N (Non-Veg), or D (No Food)") String passengerFoodChoice,
        Boolean passengerBedrollChoice,
        Boolean childBerthFlag) {
}
