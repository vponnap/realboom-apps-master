package com.rider.workflowservice.dto;

import java.util.Date;
import java.util.List;

/** The end-to-end history of one process instance: who did what, when, and with what outcome. */
public record InstanceTimeline(
        String instanceId,
        String processKey,
        String processName,
        boolean active,
        Date startedAt,
        Date endedAt,
        String subjectType,
        String subjectId,
        /** The short, quotable reference the caller started the instance with (a {@code reference} variable); null if none. */
        String reference,
        /** The final decision (APPROVED / REJECTED) once the instance has ended; null while it is running. */
        String outcome,
        List<TimelineEntry> entries
) {
}
