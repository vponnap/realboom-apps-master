package com.rider.workflowservice.dto;

import java.util.List;

/**
 * Outcome of checking a BPMN XML without deploying it.
 *
 * @param key  the process id found in the XML (null when it could not be parsed)
 * @param name the process name, if any
 */
public record DefinitionValidationResult(boolean valid, String key, String name, List<String> errors) {
}
