package com.railcab.train.search.dto;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Map;

/**
 * PNR status: the documented core of IRCTC's PNR enquiry plus station names added by this service. The wire shape
 * is flat and identical to IRCTC's own response: fields this service does not model are kept in {@link #extra()}
 * and serialised next to the named ones, so an IRCTC change never loses data. Absent fields are omitted.
 *
 * @param pnrNumber              the 10-digit PNR
 * @param journeyDate            journey date as IRCTC sends it (usually {@code yyyyMMdd} or a timestamp)
 * @param trainNumber            train number
 * @param trainName              train name
 * @param journeyClass           class code, for example {@code 3A}
 * @param sourceStation          booking source station code
 * @param sourceStationName      station name looked up by this service (falls back to the code)
 * @param destinationStation     destination station code
 * @param destinationStationName name of the destination station
 * @param reservationUpto        reservation-upto station code
 * @param reservationUptoName    name of the reservation-upto station
 * @param boardingPoint          boarding station code
 * @param boardingPointName      name of the boarding station
 * @param chartStatus            whether the chart is prepared, as IRCTC words it (for example {@code CHART NOT PREPARED})
 * @param numberOfPassengers     passenger count, when IRCTC sends it
 * @param passengerList          the passengers
 * @param extra                  every other IRCTC field, unchanged
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "PNR status. Flat; unknown IRCTC fields are passed through next to the documented ones.")
public record PnrStatusResponse(
        @Schema(example = "1234567890") String pnrNumber,
        @Schema(example = "20261020") String journeyDate,
        @Schema(example = "12627") String trainNumber,
        @Schema(example = "KARNATAKA EXP") String trainName,
        @Schema(example = "3A") String journeyClass,
        @Schema(example = "SBC") String sourceStation,
        @Schema(example = "KSR BENGALURU") String sourceStationName,
        @Schema(example = "NDLS") String destinationStation,
        @Schema(example = "NEW DELHI") String destinationStationName,
        @Schema(example = "NDLS") String reservationUpto,
        @Schema(example = "NEW DELHI") String reservationUptoName,
        @Schema(example = "SBC") String boardingPoint,
        @Schema(example = "KSR BENGALURU") String boardingPointName,
        @Schema(example = "CHART NOT PREPARED") String chartStatus,
        @Schema(example = "2") Integer numberOfPassengers,
        List<PnrPassengerItem> passengerList,
        @JsonIgnore Map<String, Object> extra) {

    /** @return the unmodelled IRCTC fields, serialised flat */
    @JsonAnyGetter
    @Override
    public Map<String, Object> extra() {
        return extra == null ? Map.of() : extra;
    }
}
