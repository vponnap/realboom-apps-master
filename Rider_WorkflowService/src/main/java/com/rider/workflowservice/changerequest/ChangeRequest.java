package com.rider.workflowservice.changerequest;

import java.util.Date;

/**
 * One row of {@code workflow_change_requests}. The snapshots are kept as the exact JSON text that was submitted;
 * {@code beforeHash} is the SHA-256 of the canonical form of {@code beforeJson} (see {@link CanonicalJson}).
 * {@code tenantId} is the organization the maker was signed in to (null for a request made without one).
 */
public record ChangeRequest(
        String id,
        String subjectType,
        String subjectId,
        String title,
        String summary,
        String beforeJson,
        String afterJson,
        String beforeHash,
        ChangeRequestStatus status,
        String maker,
        String makerComment,
        String checker,
        String checkerComment,
        String instanceId,
        String flowKey,
        String callbackUrl,
        String previousRequestId,
        Date createdAt,
        Date decidedAt,
        Date appliedAt,
        int applyAttempts,
        Date nextApplyAt,
        String applyError,
        String tenantId
) {
}
