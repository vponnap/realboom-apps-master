package com.railcab.train.booking.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * One passenger in a fare / booking request. IRCTC flags are boxed so "omitted" can be told from
 * "explicitly false".
 *
 * @param passengerName          full name as on the ID proof
 * @param passengerAge           age in years (0-125)
 * @param passengerGender        M, F or T
 * @param passengerNationality   ISO-2 country code, default IN
 * @param passengerBerthChoice   berth preference code (LB, MB, UB, SL, SU, WS, ...), optional
 * @param passengerCardType      ID card type, optional
 * @param passengerCardNumber    ID card number, optional
 * @param childBerthFlag         whether a child below 12 wants a berth
 * @param isChildWithoutBerth    inverse of {@code childBerthFlag}, kept for older app versions
 * @param concessionOpted        whether a concession is claimed
 * @param passengerConcession    concession code
 * @param passengerFoodChoice    catering choice code
 * @param passengerBedrollChoice bedroll opted
 * @param forGoConcessionOpted   give-up concession opted
 * @param psgnConcDOB            date of birth (yyyyMMdd) for concession / foreign passengers
 * @param passengerIcardFlag     whether an ID card is supplied
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PassengerInputDto(
        @NotBlank @Size(max = 50) String passengerName,
        @NotNull @Min(0) @Max(125) Integer passengerAge,
        @NotBlank @Pattern(regexp = "^[MFTmft]$", message = "gender must be M, F or T") String passengerGender,
        @Pattern(regexp = "^[A-Za-z]{2}$", message = "nationality must be a 2-letter country code") String passengerNationality,
        @Pattern(regexp = "^[A-Za-z]{0,3}$", message = "invalid berth choice") String passengerBerthChoice,
        @Size(max = 30) String passengerCardType,
        @Size(max = 30) String passengerCardNumber,
        Boolean childBerthFlag,
        Boolean isChildWithoutBerth,
        Boolean concessionOpted,
        @Size(max = 10) String passengerConcession,
        @Size(max = 2) String passengerFoodChoice,
        Boolean passengerBedrollChoice,
        Boolean forGoConcessionOpted,
        @Pattern(regexp = "^\\d{8}$", message = "psgnConcDOB must be yyyyMMdd") String psgnConcDOB,
        Boolean passengerIcardFlag) {
}
