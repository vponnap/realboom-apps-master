package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** Dismissing your own profile - the same self-target guard BlockService and ReportService apply. */
public class InvalidSuggestionDismissalException extends ApiException {
    public InvalidSuggestionDismissalException() {
        super(HttpStatus.BAD_REQUEST, "INVALID_SUGGESTION_DISMISSAL", "You cannot dismiss your own profile");
    }
}
