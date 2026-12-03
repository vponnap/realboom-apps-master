package com.rider.workflowservice.changerequest;

import java.util.Date;

/**
 * A change request without its snapshots, for lists. The owner's callback address is deliberately not shown.
 */
public record ChangeRequestView(
        String id,
        String subjectType,
        String subjectId,
        String title,
        String summary,
        ChangeRequestStatus status,
        String maker,
        String makerComment,
        String checker,
        String checkerComment,
        String instanceId,
        String flowKey,
        String previousRequestId,
        String beforeHash,
        Date createdAt,
        Date decidedAt,
        Date appliedAt,
        int applyAttempts,
        Date nextApplyAt,
        String applyError
) {

    /** The list form of {@code request}. */
    public static ChangeRequestView of(ChangeRequest request) {
        return new ChangeRequestView(request.id(), request.subjectType(), request.subjectId(), request.title(),
                request.summary(), request.status(), request.maker(), request.makerComment(), request.checker(),
                request.checkerComment(), request.instanceId(), request.flowKey(), request.previousRequestId(),
                request.beforeHash(), request.createdAt(), request.decidedAt(), request.appliedAt(),
                request.applyAttempts(), request.nextApplyAt(), request.applyError());
    }
}
