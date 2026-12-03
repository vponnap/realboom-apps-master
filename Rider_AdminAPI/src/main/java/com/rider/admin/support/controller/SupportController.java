package com.rider.admin.support.controller;

import com.rider.admin.shared.dto.ResponseObject;
import com.rider.admin.shared.enums.SupportTicketStatus;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.support.model.RefundRequest;
import com.rider.admin.support.service.SupportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/support")
@RequiredArgsConstructor
public class SupportController {

    private final SupportService supportService;

    @GetMapping("/tickets")
    public ResponseEntity<ResponseObject> list(
            @RequestParam(required = false) SupportTicketStatus status,
            @RequestParam(required = false) String assignedTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(supportService.findAll(status, assignedTo, page, size, auth)));
    }

    /** Ticket and its full thread, internal staff notes included (staff only). */
    @GetMapping("/tickets/{id}")
    public ResponseEntity<ResponseObject> get(@PathVariable String id, @AuthenticationPrincipal AuthContext auth) {
        var ticket = supportService.findById(id, auth);
        return ResponseEntity.ok(ResponseObject.success(Map.of(
                "ticket", ticket,
                "messages", ticket.getMessages() == null ? java.util.List.of() : ticket.getMessages()
        )));
    }

    @GetMapping("/tickets/sla-report")
    public ResponseEntity<ResponseObject> slaReport() {
        return ResponseEntity.ok(ResponseObject.success(supportService.getSlaReport()));
    }

    @PostMapping("/tickets")
    public ResponseEntity<ResponseObject> create(@RequestBody com.rider.admin.support.model.SupportTicket ticket,
                                                  @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(supportService.create(ticket, auth)));
    }

    @PostMapping("/tickets/{id}/assign")
    public ResponseEntity<ResponseObject> assign(@PathVariable String id,
                                                  @RequestBody Map<String, String> body,
                                                  @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(supportService.assign(id, body.get("agentId"), auth)));
    }

    @PostMapping("/tickets/{id}/resolve")
    public ResponseEntity<ResponseObject> resolve(@PathVariable String id,
                                                   @RequestBody Map<String, String> body,
                                                   @AuthenticationPrincipal AuthContext auth) {
        String notes = body.getOrDefault("notes", body.get("resolution_text"));
        return ResponseEntity.ok(ResponseObject.success(supportService.resolve(id, notes, auth)));
    }

    @PostMapping("/tickets/{id}/request-resolution-review")
    public ResponseEntity<ResponseObject> requestResolutionReview(@PathVariable String id,
                                                                    @RequestBody Map<String, String> body,
                                                                    @AuthenticationPrincipal AuthContext auth) {
        String notes = body.getOrDefault("notes", body.get("resolutionNotes"));
        return ResponseEntity.ok(ResponseObject.success(supportService.requestResolutionReview(id, notes, auth)));
    }

    @PostMapping("/tickets/{id}/escalate")
    public ResponseEntity<ResponseObject> escalate(@PathVariable String id,
                                                    @RequestBody Map<String, String> body,
                                                    @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(supportService.escalate(id, body.get("escalation_note"), auth)));
    }

    /**
     * Staff message: {@code {messageText, internal?}}. A visible reply notifies the requester of an app ticket through
     * NMS; {@code internal: true} stores a staff-only note that the requester never sees.
     */
    @PostMapping("/tickets/{id}/messages")
    public ResponseEntity<ResponseObject> addMessage(@PathVariable String id,
                                                      @RequestBody Map<String, Object> body,
                                                      @AuthenticationPrincipal AuthContext auth) {
        String text = String.valueOf(body.getOrDefault("messageText", body.getOrDefault("message_text", "")));
        boolean internal = Boolean.parseBoolean(String.valueOf(body.getOrDefault("internal", false)));
        return ResponseEntity.ok(ResponseObject.success(supportService.addMessage(id, text, internal, auth)));
    }

    @PostMapping("/refunds/initiate")
    public ResponseEntity<ResponseObject> initiateRefund(@RequestBody RefundRequest refund,
                                                          @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(supportService.initiateRefund(refund, auth)));
    }
}
