package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidRmAssignmentException extends ApiException {
    public InvalidRmAssignmentException(String message) {
        super(HttpStatus.BAD_REQUEST, "INVALID_RM_ASSIGNMENT", message);
    }
}
