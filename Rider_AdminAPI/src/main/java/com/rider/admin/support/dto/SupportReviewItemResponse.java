package com.rider.admin.support.dto;

import com.rider.admin.shared.enums.SupportTicketStatus;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

/**
 * One row of GET /v1/admin/support/reviews — an open Rider_WorkflowService task enriched with
 * its SupportTicket. Mirrors Rider_OnboardingService's ReviewItemResponse.
 */
@Data
@Builder
public class SupportReviewItemResponse {
    private String taskId;
    private String ticketId;
    private String ticketReference;
    private String resolutionNotes;
    private String raisedById;
    private String raisedByType;
    private SupportTicketStatus status;
    private Instant createdAt;
}
