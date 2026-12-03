package com.rider.customerservice.support.controller;

import com.rider.customerservice.security.OwnershipGuard;
import com.rider.customerservice.support.SupportConstants;
import com.rider.customerservice.support.dto.CreateSupportTicketRequest;
import com.rider.customerservice.support.dto.SupportTicketResponse;
import com.rider.customerservice.support.dto.UpdateTicketStatusRequest;
import com.rider.customerservice.support.service.SupportTicketService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Old customer support-ticket API. <b>Deprecated:</b> Rider_AdminAPI owns support tickets now; the apps use
 * {@code /api/v1/helpdesk/tickets} there, and the stored tickets are copied over once with
 * {@code Rider_AdminAPI/ops/migrate-support-tickets-from-customer-service.sh}. This API is removed after that copy is
 * verified; nothing new should call it.
 *
 * @deprecated use Rider_AdminAPI {@code /api/v1/helpdesk/tickets}
 */
@Deprecated(since = "2026-11-04", forRemoval = true)
@Tag(name = "Support tickets (deprecated)", description = "Replaced by Rider_AdminAPI /api/v1/helpdesk/tickets")
@RestController
@RequestMapping(SupportConstants.SUPPORT_PATH)
@RequiredArgsConstructor
public class SupportController {

    private final SupportTicketService supportTicketService;

    /** @deprecated use {@code POST /api/v1/helpdesk/tickets} (Rider_AdminAPI). The caller may only file for themselves. */
    @Deprecated(since = "2026-11-04", forRemoval = true)
    @Operation(deprecated = true, summary = "Deprecated: use POST /api/v1/helpdesk/tickets (Rider_AdminAPI)")
    @PostMapping("/tickets")
    public ResponseEntity<SupportTicketResponse> createTicket(@Valid @RequestBody CreateSupportTicketRequest request) {
        OwnershipGuard.requireSelf(request.customerId());
        return ResponseEntity.status(HttpStatus.CREATED).body(supportTicketService.createTicket(request));
    }

    /** @deprecated use {@code GET /api/v1/helpdesk/tickets/{ticketId}} (Rider_AdminAPI). */
    @Deprecated(since = "2026-11-04", forRemoval = true)
    @Operation(deprecated = true, summary = "Deprecated: use GET /api/v1/helpdesk/tickets/{ticketId} (Rider_AdminAPI)")
    @GetMapping("/tickets/{ticketId}")
    public ResponseEntity<SupportTicketResponse> getTicket(@PathVariable String ticketId) {
        return ResponseEntity.ok(supportTicketService.getTicket(ticketId));
    }

    /** @deprecated use {@code GET /api/v1/helpdesk/tickets} (Rider_AdminAPI). The caller may only list their own. */
    @Deprecated(since = "2026-11-04", forRemoval = true)
    @Operation(deprecated = true, summary = "Deprecated: use GET /api/v1/helpdesk/tickets (Rider_AdminAPI)")
    @GetMapping("/tickets")
    public ResponseEntity<List<SupportTicketResponse>> getTicketsByCustomer(@RequestParam String customerId) {
        OwnershipGuard.requireSelf(customerId);
        return ResponseEntity.ok(supportTicketService.getTicketsForCustomer(customerId));
    }

    /** @deprecated staff work tickets in Rider_AdminAPI ({@code /api/v1/admin/support/tickets}). */
    @Deprecated(since = "2026-11-04", forRemoval = true)
    @Operation(deprecated = true, summary = "Deprecated: staff use Rider_AdminAPI /api/v1/admin/support/tickets")
    @PatchMapping("/tickets/{ticketId}/status")
    public ResponseEntity<SupportTicketResponse> updateStatus(
            @PathVariable String ticketId,
            @Valid @RequestBody UpdateTicketStatusRequest request) {
        return ResponseEntity.ok(supportTicketService.updateStatus(ticketId, request.status()));
    }
}
