package com.rider.onboardingservice.service;

import com.rider.onboardingservice.domain.OnboardingDomainConstants;

/** Builds the short reference a submission is quoted by: {@code DRV-2026-000042}. */
public final class SubmissionReference {

    private SubmissionReference() {
    }

    /** Type prefix (DRV, CUS, or the first three letters of any other type), the year, and a zero-padded running number. */
    public static String format(String typeCode, int year, long number) {
        String type = typeCode == null ? "" : typeCode.trim().toUpperCase();
        String prefix = switch (type) {
            case OnboardingDomainConstants.TYPE_DRIVER -> "DRV";
            case OnboardingDomainConstants.TYPE_CUSTOMER -> "CUS";
            default -> type.isEmpty() ? "SUB" : type.substring(0, Math.min(3, type.length()));
        };
        return "%s-%d-%06d".formatted(prefix, year, number);
    }
}
