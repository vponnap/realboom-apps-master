package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** The proposal request breaks a rule: same customer on both sides, a stage that cannot follow, or a missing reason or date. */
public class InvalidProposalException extends ApiException {
    public InvalidProposalException(String message) {
        super(HttpStatus.BAD_REQUEST, "INVALID_PROPOSAL", message);
    }
}
