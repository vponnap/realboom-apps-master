package com.rider.workflowservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** BPMN 2.0 XML submitted for validation, preview or deployment. */
public record DefinitionXmlRequest(@NotBlank String xml, @Size(max = 250) String note) {

    public DefinitionXmlRequest(String xml) {
        this(xml, null);
    }
}
