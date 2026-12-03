package com.railcab.train.account.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * IRCTC user registration (IRCTC web service 7.1). Field names are IRCTC's own, so the record is
 * serialised as-is to IRCTC; null fields are omitted.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record IrctcRegisterRequest(
        @NotBlank @Size(max = 100) String userName,
        @Size(max = 10) String securityQuestion,
        @Size(max = 200) String securityAns,
        @Size(max = 5) String prefLanguage,
        @NotBlank @Size(max = 100) String firstName,
        @Size(max = 100) String middleName,
        @NotBlank @Size(max = 100) String lastName,
        @Size(max = 1) String gender,
        @Size(max = 1) String martialStatus,
        @Size(max = 8) String dob,
        @Size(max = 200) String email,
        @Size(max = 10) String occupation,
        @Size(max = 20) String mobile,
        @Size(max = 10) String nationalityId,
        @Size(max = 300) String address,
        @Size(max = 10) String countryId,
        @Size(max = 10) String pinCode,
        @Size(max = 100) String state,
        @Size(max = 100) String city,
        @Size(max = 100) String postOffice,
        @Size(max = 20) String landlineNumber,
        @Size(max = 1) String copyAddressResToOff,
        @Size(max = 300) String off_Address,
        @Size(max = 10) String off_CountryId,
        @Size(max = 10) String off_PinCode,
        @Size(max = 100) String off_State,
        @Size(max = 100) String off_City,
        @Size(max = 100) String off_PostOffice,
        @Size(max = 20) String off_LandlineNumber,
        @Size(max = 20) String uidNumber,
        @Size(max = 1) String sbicardInfo,
        @Size(max = 1) String promomail,
        @Size(max = 1) String newsletter,
        @Size(max = 300) String street,
        @Size(max = 300) String area,
        @Size(max = 100) String otherCountry,
        @Size(max = 100) String otherState,
        @Size(max = 100) String otherCity,
        @Size(max = 300) String off_area,
        @Size(max = 300) String off_Street,
        @Size(max = 100) String off_otherCountry,
        @Size(max = 100) String off_otherState,
        @Size(max = 100) String off_otherCity) {
}
