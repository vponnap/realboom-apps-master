package com.railcab.train.search.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * One day of seat availability. Field names (including the IRCTC "availablity" spelling) are kept
 * as IRCTC sends them because the mobile apps read them verbatim.
 *
 * @param availablityDate   date as "D-M-YYYY"
 * @param availablityStatus raw IRCTC status, e.g. "AVAILABLE-0042", "RAC12", "GNWL5"
 * @param reasonType        IRCTC reason type
 * @param availablityType   IRCTC availability type
 * @param currentBkgFlag    current booking flag
 * @param wlType            waiting-list type
 * @param delayFlag         delay flag
 * @param delay             delay
 * @param availabilityLabel derived label: Available, Few Seats, RAC, Waitlist or Not Available
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AvailabilityEntry(
        String availablityDate,
        String availablityStatus,
        String reasonType,
        String availablityType,
        String currentBkgFlag,
        String wlType,
        String delayFlag,
        String delay,
        String availabilityLabel) {
}
