package com.rider.workflowservice.dto;

import java.util.Date;

/** One version of a deployed process definition. */
public record ProcessDefinitionSummary(
        String key,
        String name,
        int version,
        String deploymentId,
        Date deployedAt,
        boolean suspended,
        String resourceName,
        /** UAM user id of who deployed this version from the console; null for a version bundled with the service. */
        String deployedBy,
        /** The change note given when it was deployed: what changed and why; null if none. */
        String note,
        /** UAM user id of who approved the change, when the flow requires a second person; null otherwise. */
        String approvedBy
) {
}
