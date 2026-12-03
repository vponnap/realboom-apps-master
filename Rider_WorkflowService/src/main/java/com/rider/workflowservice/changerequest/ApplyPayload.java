package com.rider.workflowservice.changerequest;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * What the owner of the data receives to apply an approved change (POSTed as JSON to the request's callback URL).
 * {@code changeRequestId} never changes between attempts, so the owner can de-duplicate on it.
 *
 * @param changeRequestId the request's id
 * @param subjectType     as submitted
 * @param subjectId       as submitted
 * @param before          the value the maker saw; the owner must check it still matches
 * @param after           the approved value to apply
 * @param beforeHash      SHA-256 (hex) of the canonical JSON of {@code before}; see {@link CanonicalJson}
 * @param approvedBy      user id of the checker
 * @param approvedAt      ISO-8601 instant of the approval
 * @param checkerComment  the checker's note, may be null
 */
public record ApplyPayload(
        String changeRequestId,
        String subjectType,
        String subjectId,
        JsonNode before,
        JsonNode after,
        String beforeHash,
        String approvedBy,
        String approvedAt,
        String checkerComment
) {
}
