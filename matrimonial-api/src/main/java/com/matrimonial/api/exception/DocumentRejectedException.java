package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/**
 * The document store (Rider_DMS) refused an upload as invalid: a document type that is unknown, inactive or of another
 * category, a size or format rule, a failed malware scan. The message is DMS's own, written for the person who uploaded.
 */
public class DocumentRejectedException extends ApiException {

    public DocumentRejectedException(String message) {
        super(HttpStatus.BAD_REQUEST, "DOCUMENT_REJECTED", message);
    }
}
