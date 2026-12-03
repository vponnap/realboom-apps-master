package com.rider.workflowservice.dto;

import java.util.List;

/** A definition's source XML plus every deployed version of its key (newest first). */
public record ProcessDefinitionDetail(
        ProcessDefinitionSummary definition,
        String xml,
        List<ProcessDefinitionSummary> versions
) {
}
