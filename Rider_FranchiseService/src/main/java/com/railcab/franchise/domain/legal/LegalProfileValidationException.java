package com.railcab.franchise.domain.legal;

import com.railcab.franchise.domain.FranchiseException;

/**
 * A legal profile breaks a rule: a 400 whose message is a translatable key (for example {@code legalProfile.invalidTaxId}) and
 * which names the field at fault (for example {@code taxIds[1].value}).
 */
public class LegalProfileValidationException extends FranchiseException {

    private final String field;

    public LegalProfileValidationException(String field, String messageKey) {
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
