package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class RmAssignmentNotFoundException extends ApiException {
    public RmAssignmentNotFoundException() {
        super(HttpStatus.NOT_FOUND, "RM_ASSIGNMENT_NOT_FOUND", "No relationship manager is assigned to this profile");
    }
}
