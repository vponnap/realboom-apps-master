package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** A side has no recorded consent to be shown. */
public class ProposalConsentRequiredException extends ApiException {
    public ProposalConsentRequiredException() {
        super(HttpStatus.CONFLICT, "PROPOSAL_CONSENT_REQUIRED", "Both customers must have given consent to be shown before a proposal is made");
    }
}
