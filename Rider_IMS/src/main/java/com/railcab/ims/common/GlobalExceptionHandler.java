package com.railcab.ims.common;

import java.net.URI;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Renders every error as an RFC 9457 problem-details body with a stable {@code type} (§9.1, §9.4).
 * {@code type} values are plain identifiers, not resolvable URIs — the FSD calls only for a
 * "stable machine-readable type", not a published problem-type registry.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ImsException.class)
    public ProblemDetail handleImsException(ImsException ex) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(ex.status(), ex.getMessage());
        detail.setType(URI.create("urn:railcab:ims:" + ex.type()));
        if (ex instanceof VersionConflictException vce) {
            detail.setProperty("currentVersion", vce.currentVersion());
        }
        if (ex instanceof InsufficientStockException ise) {
            detail.setProperty("available", ise.available());
        }
        if (ex instanceof BusinessRuleViolationException brve) {
            detail.setProperty("ruleId", brve.ruleId());
        }
        return detail;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request failed validation");
        detail.setType(URI.create("urn:railcab:ims:invalid-request"));
        detail.setProperty("errors", ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> new FieldValidationError(fe.getField(), fe.getDefaultMessage()))
                .toList());
        return detail;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleUnreadable(HttpMessageNotReadableException ex) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Malformed request body");
        detail.setType(URI.create("urn:railcab:ims:invalid-request"));
        return detail;
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "Caller lacks permission for this operation");
        detail.setType(URI.create("urn:railcab:ims:out-of-scope"));
        return detail;
    }

    public record FieldValidationError(String field, String message) {
    }
}
