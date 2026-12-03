package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/**
 * The organization does not run through franchises today (its operating model is neither FRANCHISE nor HYBRID, docs/OPERATING_MODEL_DESIGN.md), so
 * no franchise proposal can be started: a new sale follows the model in force, while proposals already started keep theirs.
 */
public class FranchiseModelNotInUseException extends ApiException {
    public FranchiseModelNotInUseException() {
        super(HttpStatus.CONFLICT, "FRANCHISE_MODEL_NOT_IN_USE", "This organization does not run through franchises");
    }
}
