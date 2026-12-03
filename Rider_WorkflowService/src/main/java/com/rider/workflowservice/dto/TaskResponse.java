package com.rider.workflowservice.dto;

import java.util.Date;
import java.util.List;
import java.util.Map;

public record TaskResponse(
        String taskId,
        String processInstanceId,
        String processKey,
        /** The step's name in the process diagram, e.g. "Verify documents". */
        String taskName,
        /** The step's id in the process definition, e.g. "documentCheck". */
        String taskKey,
        Date createdAt,
        Map<String, Object> variables,
        /** UAM user id the task is assigned to; null while it is unassigned. */
        String assignee,
        /** UAM user ids that may take the task while it is unassigned; empty when it is open to everyone. */
        List<String> candidateUsers,
        /** UAM role codes whose holders may take the task while it is unassigned; empty when none are set. */
        List<String> candidateGroups,
        /** The step's SLA deadline (from flowable:dueDate); null when the step has none. */
        Date dueDate,
        /** True when the deadline has passed and the task is still open. */
        boolean overdue
) {
}
