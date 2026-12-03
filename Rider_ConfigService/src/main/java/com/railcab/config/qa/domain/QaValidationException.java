package com.railcab.config.qa.domain;

import java.util.List;

/** A QA request was rejected; carries every problem found (bounded), each as {@code field: message}. */
public class QaValidationException extends RuntimeException {

    private final transient List<String> problems;

    public QaValidationException(List<String> problems) {
        super(QaConstants.MESSAGE_INVALID);
        this.problems = List.copyOf(problems);
    }

    public List<String> getProblems() {
        return problems;
    }
}
