package com.rider.rideservice.share.controller;

import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.share.dto.ShareLinkResponse;
import com.rider.rideservice.share.service.RideShareLinkService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The rider's live-trip share links (contract section 7.4). Gateway privileges: RIDE_SHARE_LINK_CREATE,
 * RIDE_SHARE_LINK_DELETE.
 */
@RestController
@RequestMapping("/api/v1/ride/rides/{rideId}/share-links")
@RequiredArgsConstructor
@Tag(name = "Trip sharing", description = "Live trip share links for the rider's own ride, read by anyone with the link through GET /api/v1/ride/public/track.")
public class RideShareLinkController {

    private final RideShareLinkService shareLinkService;

    @Operation(summary = "Share the live trip",
            description = "Only the ride's rider, from driver assignment until the trip ends (DRIVER_ASSIGNED..RIDE_STARTED or EARLY_DROP_REQUESTED). Answers {url, expiresAt}; url = {ride.share.baseUrl, else rider.share.default-base-url}/track#{token}. While a link is active, a new call issues another token with the same expiry (the earlier link keeps working).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Link issued"),
            @ApiResponse(responseCode = "403", description = "errorCode RIDE_NOT_RIDE_CUSTOMER"),
            @ApiResponse(responseCode = "404", description = "No ride with this id (in the caller's organization)"),
            @ApiResponse(responseCode = "409", description = "errorCode RIDE_INVALID_STATE: ride not in a shareable status"),
            @ApiResponse(responseCode = "503", description = "errorCode RIDE_SHARE_NOT_CONFIGURED: ride.share.baseUrl and rider.share.default-base-url (RIDE_SHARE_BASE_URL) are both empty")
    })
    @PostMapping
    public ResponseEntity<ShareLinkResponse> create(@PathVariable @Parameter(description = "Ride id") String rideId,
                                                    @AuthenticationPrincipal AuthPrincipal principal) {
        return ResponseEntity.ok(shareLinkService.create(rideId, principal));
    }

    @Operation(summary = "Stop sharing the live trip",
            description = "Revokes every share link of the ride; their public reads answer 404 from now on. Idempotent.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Sharing stopped (or nothing was shared)"),
            @ApiResponse(responseCode = "403", description = "errorCode RIDE_NOT_RIDE_CUSTOMER"),
            @ApiResponse(responseCode = "404", description = "No ride with this id (in the caller's organization)")
    })
    @DeleteMapping
    public ResponseEntity<Void> revoke(@PathVariable @Parameter(description = "Ride id") String rideId,
                                       @AuthenticationPrincipal AuthPrincipal principal) {
        shareLinkService.revoke(rideId, principal);
        return ResponseEntity.noContent().build();
    }
}
