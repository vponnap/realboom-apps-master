package com.railcab.train.traveluser.dto;

import com.railcab.train.traveluser.TravelUserConstants;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A new saved passenger.
 *
 * @param fullName               passenger name, 2 to 200 characters
 * @param age                    age 0 to 125
 * @param gender                 M, F or T
 * @param berthPreference        berth preference text
 * @param nationality            nationality, default India
 * @param passengerFoodChoice    V, N or D (default D)
 * @param passengerBedrollChoice bedroll wanted
 * @param childBerthFlag         child berth wanted
 */
public record CreateTravelUserRequest(
        @NotBlank @Size(min = TravelUserConstants.MIN_NAME_LENGTH, max = TravelUserConstants.MAX_NAME_LENGTH) String fullName,
        @NotNull @Min(0) @Max(TravelUserConstants.MAX_AGE) Integer age,
        @NotNull @Pattern(regexp = TravelUserConstants.GENDER_PATTERN, message = "gender must be M (Male), F (Female), or T (Transgender)") String gender,
        @Size(max = 50) String berthPreference,
        @Size(max = 100) String nationality,
        @Pattern(regexp = TravelUserConstants.FOOD_PATTERN, message = "passengerFoodChoice must be V (Veg), N (Non-Veg), or D (No Food)") String passengerFoodChoice,
        Boolean passengerBedrollChoice,
        Boolean childBerthFlag) {
}
