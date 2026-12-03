package com.railcab.config.coverage.domain;

import java.util.List;

/** The collector document was rejected; carries every problem found (bounded). */
public class CoverageValidationException extends RuntimeException {

    private final List<String> problems;

    public CoverageValidationException(List<String> problems) {
        super("Coverage document is invalid");
        this.problems = List.copyOf(problems);
    }

    public List<String> getProblems() {
        return problems;
    }
}
