package com.rider.rideservice.share.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

/**
 * Answer of the public {@code GET /api/v1/ride/public/track} (contract section 7.4). Only what a person watching the
 * trip needs: no phone numbers, no rider data, no OTP, no fare. Unknown values are left out. After the ride ended it is
 * just {@code {"status":"ENDED"}}.
 *
 * @param status            the ride status while live, {@code ENDED} afterwards
 * @param driverFirstName   first word of the driver's name
 * @param locationUpdatedAt when {@code lat}/{@code lng} were reported
 * @param etaMinutes        coarse minutes to the pickup (before pickup) or to the drop (during the trip)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PublicTrackResponse(
        String status,
        String driverFirstName,
        String driverPhotoUrl,
        String vehicleModel,
        String vehicleNumber,
        String vehicleType,
        Double lat,
        Double lng,
        Double heading,
        Instant locationUpdatedAt,
        TrackPoint pickup,
        TrackPoint drop,
        Integer etaMinutes
) {

    /** The answer for a ride that is no longer trackable. */
    public static PublicTrackResponse ended(String endedStatus) {
        return new PublicTrackResponse(endedStatus, null, null, null, null, null, null, null, null, null, null, null,
                null);
    }

    /** A pickup or drop point with its address label. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record TrackPoint(Double lat, Double lng, String label) {
    }
}
