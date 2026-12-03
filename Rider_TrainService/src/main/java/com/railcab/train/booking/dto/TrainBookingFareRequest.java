package com.railcab.train.booking.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Body of {@code validate-fare} and {@code initiate}. Both build the same IRCTC fare enquiry; only
 * {@code initiate} uses {@code clientTransactionId}, {@code trainName} and {@code contactEmail}.
 * The IRCTC login is always the caller's own linked account: a client-supplied login is ignored.
 * Amounts are never accepted from the client.
 *
 * @param trainNo                 train number
 * @param trainName               train name (display only)
 * @param journeyDate             yyyyMMdd, dd-MM-yyyy or yyyy-MM-dd
 * @param fromStn                 origin station code
 * @param toStn                   destination station code
 * @param jClass                  journey class code
 * @param jQuota                  quota code
 * @param mobileNumber            contact mobile (10 digits)
 * @param contactEmail            contact email
 * @param passengers              1 to 6 passengers
 * @param infantList              up to 2 infants
 * @param boardingPoint           boarding station, defaults to {@code fromStn}
 * @param clientTransactionId     client-chosen idempotency key, 8-64 chars of A-Z a-z 0-9 _ -; generated when absent
 * @param travelInsuranceOpted    whether travel insurance is bought
 * @param reservationChoice       IRCTC reservation choice code
 * @param gstDetails              GST details object for the invoice, optional
 * @param autoUpgradationSelected auto-upgrade opted
 * @param coachId                 preferred coach
 * @param ssQuotaSplitCoach       senior-citizen quota split coach flag
 * @param freeCanFeesFlag         free-cancellation flag
 * @param atasOpted               alternate train accommodation flag
 * @param agentDeviceId           device id
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TrainBookingFareRequest(
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9]{3,10}$", message = "invalid train number") String trainNo,
        @Size(max = 200) String trainName,
        @NotBlank @Size(max = 10) String journeyDate,
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9]{1,10}$", message = "invalid station code") String fromStn,
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9]{1,10}$", message = "invalid station code") String toStn,
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9]{1,3}$", message = "invalid class") String jClass,
        @NotBlank @Pattern(regexp = "^[A-Za-z]{2}$", message = "invalid quota") String jQuota,
        @NotBlank @Pattern(regexp = "^\\d{10}$", message = "mobile number must be 10 digits") String mobileNumber,
        @Email @Size(max = 200) String contactEmail,
        @NotEmpty @Size(max = 6, message = "at most 6 passengers") List<@Valid PassengerInputDto> passengers,
        @Size(max = 2, message = "at most 2 infants") List<@Valid InfantInputDto> infantList,
        @Pattern(regexp = "^[A-Za-z0-9]{1,10}$", message = "invalid station code") String boardingPoint,
        @Pattern(regexp = "^[A-Za-z0-9_-]{8,64}$", message = "invalid clientTransactionId") String clientTransactionId,
        Boolean travelInsuranceOpted,
        @Pattern(regexp = "^\\d{1,2}$", message = "invalid reservation choice") String reservationChoice,
        JsonNode gstDetails,
        Boolean autoUpgradationSelected,
        @Size(max = 20) String coachId,
        @Size(max = 10) String ssQuotaSplitCoach,
        @Size(max = 10) String freeCanFeesFlag,
        @Size(max = 10) String atasOpted,
        @Size(max = 64) String agentDeviceId) {
}
