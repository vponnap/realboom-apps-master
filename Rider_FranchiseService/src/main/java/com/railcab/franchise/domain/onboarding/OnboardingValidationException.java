package com.railcab.franchise.domain.onboarding;

import com.railcab.franchise.domain.FranchiseException;

/**
 * Onboarding data breaks a rule: a 400 whose message is a translatable key (for example {@code franchiseOnboarding.invalidIban})
 * and which names the field at fault (for example {@code iban}).
 */
public class OnboardingValidationException extends FranchiseException {

    private final String field;

    public OnboardingValidationException(String field, String messageKey) {
        super(Kind.INVALID, messageKey);
        this.field = field;
    }

    /** Dotted path of the field at fault. */
    public String field() {
        return field;
    }

    /** The translatable message key. */
    public String messageKey() {
        return getMessage();
    }
}
