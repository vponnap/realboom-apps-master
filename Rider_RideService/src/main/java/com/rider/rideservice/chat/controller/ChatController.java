package com.rider.rideservice.chat.controller;

import com.rider.rideservice.chat.dto.ChatMessageDto;
import com.rider.rideservice.chat.dto.SendChatMessageRequest;
import com.rider.rideservice.chat.service.ChatService;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.shared.dto.ResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Ride chat REST surface. Mounted under /api/v1 via ApiVersionConfig (same mechanism as
 * every other @RestController in this service). Path shape follows this service's own
 * ride-centric convention (`/rides/{rideId}/...`, see RideController/SosController) rather
 * than the monolith's `/booking/{rideId}/chat` — same endpoints, adapted prefix.
 *
 * Live delivery is via STOMP on /topic/rides/{rideId}/chat (see README "WebSocket contract");
 * these endpoints are the send action and the durable history fetch (e.g. on chat-screen
 * open / reconnect), matching the monolith's REST-send-plus-WebSocket-fanout shape.
 */
@RestController
@RequestMapping("/api/v1/ride/rides/{rideId}/chat")
@RequiredArgsConstructor
@Tag(name = "Ride Chat", description = "In-ride text chat between rider and driver — REST send-and-fetch, with live fanout over STOMP on /topic/rides/{rideId}/chat.")
public class ChatController {

    private final ChatService chatService;

    @Operation(summary = "Send a chat message",
            description = "senderId/senderRole are derived from the caller's JWT principal, not the request body. The caller must be a participant (the ride's own customerId or driverId) — an ADMIN cannot send. Broadcasts the saved message on the ride's chat topic.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Message saved and broadcast"),
            @ApiResponse(responseCode = "403", description = "Caller is not a participant in this ride"),
            @ApiResponse(responseCode = "404", description = "No ride with this id")
    })
    @PostMapping
    public ResponseEntity<ResponseObject> sendMessage(
            @PathVariable @Parameter(description = "Ride id") String rideId,
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody SendChatMessageRequest request) {
        ChatMessageDto dto = chatService.sendMessage(rideId, principal, request.message());
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(dto).build());
    }

    @Operation(summary = "Get chat history",
            description = "Full message history for the ride, oldest-first. Unlike sending, an ADMIN/ops principal may read (read-only access is allowed for support purposes).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Messages returned (possibly empty)"),
            @ApiResponse(responseCode = "403", description = "Caller is not a participant in (or ADMIN for) this ride"),
            @ApiResponse(responseCode = "404", description = "No ride with this id")
    })
    @GetMapping
    public ResponseEntity<ResponseObject> getMessages(
            @PathVariable @Parameter(description = "Ride id") String rideId,
            @AuthenticationPrincipal AuthPrincipal principal) {
        List<ChatMessageDto> messages = chatService.getMessages(rideId, principal);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(messages).build());
    }
}
