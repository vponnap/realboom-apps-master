package com.railcab.train.search.dto;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Map;

/**
 * One passenger of a PNR status. Only the fields a screen needs are named; everything else IRCTC sends is kept in
 * {@link #extra()} and serialised flat next to the named fields.
 *
 * @param passengerSerialNumber 1-based passenger position
 * @param bookingStatus         status when booked, for example {@code CNF} or {@code WL/12}
 * @param currentStatus         status now, for example {@code CNF}, {@code RAC/3} or {@code CAN}
 * @param bookingCoachId        coach at booking time
 * @param bookingBerthNo        berth number at booking time
 * @param bookingBerthCode      berth type at booking time, for example {@code LB}
 * @param currentCoachId        coach now
 * @param currentBerthNo        berth number now
 * @param currentBerthCode      berth type now
 * @param extra                 any other IRCTC field of the passenger, unchanged
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "One passenger of a PNR status; unknown IRCTC fields are passed through next to these.")
public record PnrPassengerItem(
        @Schema(example = "1") String passengerSerialNumber,
        @Schema(example = "CNF") String bookingStatus,
        @Schema(example = "CNF") String currentStatus,
        @Schema(example = "B2") String bookingCoachId,
        @Schema(example = "34") String bookingBerthNo,
        @Schema(example = "LB") String bookingBerthCode,
        @Schema(example = "B2") String currentCoachId,
        @Schema(example = "34") String currentBerthNo,
        @Schema(example = "LB") String currentBerthCode,
        @JsonIgnore Map<String, Object> extra) {

    /** @return the unmodelled IRCTC fields, serialised flat */
    @JsonAnyGetter
    @Override
    public Map<String, Object> extra() {
        return extra == null ? Map.of() : extra;
    }
}
