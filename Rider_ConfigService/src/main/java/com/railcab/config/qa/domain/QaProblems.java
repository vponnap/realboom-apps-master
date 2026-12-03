package com.railcab.config.qa.domain;

import java.util.ArrayList;
import java.util.List;

/** Bounded list of validation problems. */
final class QaProblems {

    private final List<String> list = new ArrayList<>();

    void add(String problem) {
        if (list.size() < QaConstants.MAX_ERRORS) {
            list.add(problem);
        }
    }

    boolean full() {
        return list.size() >= QaConstants.MAX_ERRORS;
    }

    void throwIfAny() {
        if (!list.isEmpty()) {
            throw new QaValidationException(list);
        }
    }
}
