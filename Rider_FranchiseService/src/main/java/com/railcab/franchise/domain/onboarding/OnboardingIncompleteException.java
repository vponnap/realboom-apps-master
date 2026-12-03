package com.railcab.franchise.domain.onboarding;

import java.util.List;

import com.railcab.franchise.domain.FranchiseException;

/** Activation was asked for a franchise whose checklist is not complete: a 409 that lists the checklist keys still missing. */
public class OnboardingIncompleteException extends FranchiseException {

    private final transient List<String> missing;

    public OnboardingIncompleteException(List<String> missing) {
        super(Kind.CONFLICT, OnboardingConstants.INCOMPLETE);
        this.missing = missing == null ? List.of() : List.copyOf(missing);
    }

    /** The checklist keys that are not complete, in checklist order. */
    public List<String> missing() {
        return missing;
    }
}
