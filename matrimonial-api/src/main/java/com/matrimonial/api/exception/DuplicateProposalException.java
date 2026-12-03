package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** The pair already has a proposal that has not ended. */
public class DuplicateProposalException extends ApiException {
    public DuplicateProposalException() {
        super(HttpStatus.CONFLICT, "PROPOSAL_ALREADY_OPEN", "An open proposal already exists between these two customers");
    }
}
