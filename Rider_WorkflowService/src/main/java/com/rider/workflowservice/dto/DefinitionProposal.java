package com.rider.workflowservice.dto;

import java.util.Date;

/** A change to a workflow definition waiting for (or past) a second person's decision. */
public record DefinitionProposal(
        String id,
        String processKey,
        String processName,
        /** The proposed BPMN; omitted from lists. */
        String xml,
        String note,
        String proposedBy,
        Date proposedAt,
        /** PENDING, APPROVED, REJECTED or WITHDRAWN. */
        String status,
        String decidedBy,
        Date decidedAt,
        /** Why it was rejected, when it was. */
        String decisionNote,
        /** The version it became, when approved. */
        Integer deployedVersion
) {
}
