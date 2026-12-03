package com.rider.rideservice.share.controller;

import com.rider.rideservice.security.SecurityConstants;
import com.rider.rideservice.share.ShareLinkConstants;
import com.rider.rideservice.share.dto.PublicTrackResponse;
import com.rider.rideservice.share.service.RideShareLinkService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public trip-tracking read for the page behind a share link (Rider_Web route {@code /track}). No login: the share
 * token in {@code X-Share-Token} is the only credential (it travels after '#' in the link, so it never appears in a URL
 * or an access log). Plain JSON (no envelope), never cached; anything other than a live or just-ended trip is a bare 404
 * that says nothing about why. Permitted for GET only (SecurityConfig); the gateway rate-limits it per IP.
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "Public trip tracking", description = "Read of a shared live trip by its share token; no login.")
public class PublicTrackController {

    private final RideShareLinkService shareLinkService;

    @Operation(summary = "Read a shared trip",
            description = "200 {status, driverFirstName, driverPhotoUrl, vehicleModel, vehicleNumber, vehicleType, lat, lng, heading, locationUpdatedAt, pickup:{lat,lng,label}, drop:{lat,lng,label}, etaMinutes} while the trip is live (unknown fields omitted); 200 {status: ENDED} for ride.share.endedGraceMinutes after it ended; 404 with no body otherwise (unknown, revoked or expired token). No phone numbers, rider data, OTP or fare.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Live trip, or {status: ENDED}"),
            @ApiResponse(responseCode = "404", description = "Unknown, revoked or expired link (no detail)")
    })
    @GetMapping(SecurityConstants.PUBLIC_TRACK_PATH)
    public ResponseEntity<PublicTrackResponse> track(
            @RequestHeader(value = ShareLinkConstants.SHARE_TOKEN_HEADER, required = false)
            @Parameter(description = "The share token from the link (the part after #)") String token) {
        return shareLinkService.track(token)
                .map(body -> ResponseEntity.ok().headers(publicHeaders()).body(body))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).headers(publicHeaders()).build());
    }

    private static HttpHeaders publicHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setCacheControl(ShareLinkConstants.CACHE_CONTROL_NO_STORE);
        headers.set(ShareLinkConstants.ROBOTS_HEADER, ShareLinkConstants.ROBOTS_NOINDEX);
        return headers;
    }
}
