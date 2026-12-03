package com.rider.admin.support.dto;

import java.time.Instant;

/**
 * A ticket as its requester sees it (docs/RIDE_COMPLETION_SHARING_SUPPORT_CASH.md, 7.5). Staff-only fields
 * (assignee, notes, SLA, workflow) are never part of it.
 *
 * @param status OPEN, IN_PROGRESS, RESOLVED or CLOSED (staff-side states are shown as IN_PROGRESS)
 */
public record HelpdeskTicketResponse(
        String id,
        String subject,
        String category,
        String status,
        String rideId,
        Instant createdAt,
        Instant updatedAt,
        Instant lastMessageAt,
        boolean unreadForRequester) {
}
