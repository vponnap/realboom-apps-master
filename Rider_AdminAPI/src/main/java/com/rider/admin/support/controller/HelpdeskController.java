package com.rider.admin.support.controller;

import com.rider.admin.shared.dto.ResponseObject;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.support.HelpdeskConstants;
import com.rider.admin.support.dto.HelpdeskMessageCreateRequest;
import com.rider.admin.support.dto.HelpdeskTicketCreateRequest;
import com.rider.admin.support.service.HelpdeskRequesterResolver;
import com.rider.admin.support.service.HelpdeskService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Customer and driver help desk (privileges HELPDESK_TICKET_*, checked at the gateway). The requester (user id,
 * CUSTOMER or DRIVER, organization) always comes from the access token. Every answer is AdminAPI's
 * {@link ResponseObject} envelope: {@code {status, data, message?, errorCode?, timestamp}}.
 */
@RestController
@RequestMapping(HelpdeskConstants.TICKETS_PATH)
@RequiredArgsConstructor
@Tag(name = "Help desk", description = "Support tickets of the signed-in customer or driver")
public class HelpdeskController {

    private final HelpdeskService helpdesk;

    @PostMapping
    @Operation(summary = "Open a ticket {subject, category, message, rideId?}")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Ticket created"),
            @ApiResponse(responseCode = "400", description = "VALIDATION_ERROR"),
            @ApiResponse(responseCode = "403", description = "HELPDESK_REQUESTER_NOT_ALLOWED: not a customer or driver")
    })
    public ResponseEntity<ResponseObject> create(@Valid @RequestBody HelpdeskTicketCreateRequest request,
                                                 @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ResponseObject.success(
                helpdesk.create(HelpdeskRequesterResolver.resolve(auth), request)));
    }

    @GetMapping
    @Operation(summary = "My tickets, newest first {items, page, size, total} (size max 50)")
    public ResponseEntity<ResponseObject> list(@RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "" + HelpdeskConstants.DEFAULT_PAGE_SIZE) int size,
                                               @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(
                helpdesk.list(HelpdeskRequesterResolver.resolve(auth), page, size)));
    }

    @GetMapping("/{ticketId}")
    @Operation(summary = "One of my tickets")
    @ApiResponse(responseCode = "404", description = "No such ticket, or not the caller's")
    public ResponseEntity<ResponseObject> get(@PathVariable String ticketId, @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(
                helpdesk.get(HelpdeskRequesterResolver.resolve(auth), ticketId)));
    }

    @GetMapping("/{ticketId}/messages")
    @Operation(summary = "The ticket's conversation, oldest first (staff notes excluded); marks support replies as read")
    @ApiResponse(responseCode = "404", description = "No such ticket, or not the caller's")
    public ResponseEntity<ResponseObject> messages(@PathVariable String ticketId,
                                                   @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(
                helpdesk.messages(HelpdeskRequesterResolver.resolve(auth), ticketId)));
    }

    @PostMapping("/{ticketId}/messages")
    @Operation(summary = "Reply on my ticket {body} (1..2000 characters)")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Message added"),
            @ApiResponse(responseCode = "404", description = "No such ticket, or not the caller's"),
            @ApiResponse(responseCode = "409", description = "TICKET_CLOSED")
    })
    public ResponseEntity<ResponseObject> reply(@PathVariable String ticketId,
                                                @Valid @RequestBody HelpdeskMessageCreateRequest request,
                                                @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ResponseObject.success(
                helpdesk.reply(HelpdeskRequesterResolver.resolve(auth), ticketId, request.body())));
    }
}
