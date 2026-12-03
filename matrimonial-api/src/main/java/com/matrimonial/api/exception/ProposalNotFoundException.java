package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** No such proposal in the caller's organization and franchises; looks exactly like one that does not exist. */
public class ProposalNotFoundException extends ApiException {
    public ProposalNotFoundException() {
        super(HttpStatus.NOT_FOUND, "PROPOSAL_NOT_FOUND", "Proposal not found");
    }
}
