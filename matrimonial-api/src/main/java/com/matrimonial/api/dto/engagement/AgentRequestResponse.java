package com.matrimonial.api.dto.engagement;

import java.time.Instant;

/**
 * A customer's request to their agent about another customer. No contact details of the other customer, and no reason for an end.
 * The meeting date and place are shown only while a meeting is set.
 */
public record AgentRequestResponse(
        String id,
        String profileId,
        String fullName,
        String city,
        String primaryPhotoId,
        AgentRequestStatus status,
        Instant meetingAt,
        String meetingVenue,
        Instant createdAt,
        Instant updatedAt) {
}
