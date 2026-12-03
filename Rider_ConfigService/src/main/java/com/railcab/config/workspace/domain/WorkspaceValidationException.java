package com.railcab.config.workspace.domain;

import java.util.List;

/** A request that breaks a rule of the workspace; each problem is {@code field: message}. */
public class WorkspaceValidationException extends RuntimeException {

    private final transient List<String> problems;

    public WorkspaceValidationException(List<String> problems) {
        super("Invalid workspace item: " + String.join("; ", problems));
        this.problems = List.copyOf(problems);
    }

    public List<String> getProblems() {
        return problems;
    }
}
