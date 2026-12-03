package com.rider.rideservice.chat.controller;

import com.rider.rideservice.chat.service.CallSignalingService;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.shared.dto.ResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * In-ride call *signaling* REST surface — ported from the monolith's booking.chat.CallController.
 * See CallSignalingService's javadoc for what this actually is (an invite/answer/decline/end
 * relay over STOMP, not WebRTC media) and for the topic-naming and ownership adaptations.
 * Mounted under /api/v1 via ApiVersionConfig, path shape follows this service's ride-centric
 * convention (`/rides/{rideId}/call/...`) rather than the monolith's `/call/{rideId}/...`.
 */
@RestController
@RequestMapping("/api/v1/ride/rides/{rideId}/call")
@RequiredArgsConstructor
@Tag(name = "Call Signaling", description = "In-ride call *signaling* only (invite/answer/decline/end), relayed over STOMP on /topic/rides/{rideId}/call — not a WebRTC media path; the actual audio call happens out of band.")
public class CallController {

    private final CallSignalingService callSignalingService;

    @Operation(summary = "Initiate a call invite",
            description = "Only valid while the driver is still en route to / waiting at pickup (DRIVER_ASSIGNED through DRIVER_AT_PICKUP) — there's no operational need to call once the trip has started.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Invite broadcast"),
            @ApiResponse(responseCode = "400", description = "Ride is outside the call-eligible status window"),
            @ApiResponse(responseCode = "403", description = "Caller is not a participant in this ride"),
            @ApiResponse(responseCode = "404", description = "No ride with this id")
    })
    @PostMapping("/initiate")
    public ResponseEntity<ResponseObject> initiate(@PathVariable @Parameter(description = "Ride id") String rideId,
                                                     @AuthenticationPrincipal AuthPrincipal principal) {
        callSignalingService.initiateCall(rideId, principal);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object("Call initiated").build());
    }

    @Operation(summary = "Decline a call invite",
            description = "Broadcast to the other party that this call was declined.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Decline broadcast"),
            @ApiResponse(responseCode = "403", description = "Caller is not a participant in this ride"),
            @ApiResponse(responseCode = "404", description = "No ride with this id")
    })
    @PostMapping("/decline")
    public ResponseEntity<ResponseObject> decline(@PathVariable @Parameter(description = "Ride id") String rideId,
                                                    @AuthenticationPrincipal AuthPrincipal principal) {
        callSignalingService.declineCall(rideId, principal);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object("Call declined").build());
    }

    @Operation(summary = "Answer a call invite",
            description = "Broadcast to the other party that this call was answered.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Answer broadcast"),
            @ApiResponse(responseCode = "403", description = "Caller is not a participant in this ride"),
            @ApiResponse(responseCode = "404", description = "No ride with this id")
    })
    @PostMapping("/answer")
    public ResponseEntity<ResponseObject> answer(@PathVariable @Parameter(description = "Ride id") String rideId,
                                                   @AuthenticationPrincipal AuthPrincipal principal) {
        callSignalingService.answerCall(rideId, principal);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object("Call answered").build());
    }

    @Operation(summary = "End an active call",
            description = "Broadcast to the other party that this call has ended.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "End broadcast"),
            @ApiResponse(responseCode = "403", description = "Caller is not a participant in this ride"),
            @ApiResponse(responseCode = "404", description = "No ride with this id")
    })
    @PostMapping("/end")
    public ResponseEntity<ResponseObject> end(@PathVariable @Parameter(description = "Ride id") String rideId,
                                                @AuthenticationPrincipal AuthPrincipal principal) {
        callSignalingService.endCall(rideId, principal);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object("Call ended").build());
    }
}
