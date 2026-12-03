package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** No such complaint, or the caller may not reach it. */
public class ComplaintNotFoundException extends ApiException {
    public ComplaintNotFoundException() {
        super(HttpStatus.NOT_FOUND, "COMPLAINT_NOT_FOUND", "Complaint not found");
    }
}
