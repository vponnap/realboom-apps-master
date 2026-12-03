package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** The search service cannot be reached right now; searching is unavailable rather than silently returning nothing. */
public class SearchUnavailableException extends ApiException {
    public SearchUnavailableException() {
        super(HttpStatus.SERVICE_UNAVAILABLE, "SEARCH_UNAVAILABLE", "Search is temporarily unavailable. Please try again shortly.");
    }
}
