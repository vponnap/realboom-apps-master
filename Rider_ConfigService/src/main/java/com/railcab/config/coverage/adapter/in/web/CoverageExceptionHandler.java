package com.railcab.config.coverage.adapter.in.web;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.railcab.config.common.CommonResponseObject;
import com.railcab.config.common.FieldValidationError;
import com.railcab.config.coverage.domain.CoverageRunNotFoundException;
import com.railcab.config.coverage.domain.CoverageValidationException;

/** Maps the coverage domain exceptions to the standard envelope (400 with field errors, 404). */
@RestControllerAdvice(assignableTypes = CoverageController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CoverageExceptionHandler {

    @ExceptionHandler(CoverageValidationException.class)
    public ResponseEntity<CommonResponseObject> invalid(CoverageValidationException ex) {
        return ResponseEntity.badRequest().body(CommonResponseObject.validationFailure(
                ex.getProblems().stream().map(CoverageExceptionHandler::toError).toList()));
    }

    @ExceptionHandler(CoverageRunNotFoundException.class)
    public ResponseEntity<CommonResponseObject> notFound(CoverageRunNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(CommonResponseObject.failure(ex.getMessage()));
    }

    private static FieldValidationError toError(String problem) {
        int colon = problem.indexOf(": ");
        return colon < 0 ? new FieldValidationError("document", problem)
                : new FieldValidationError(problem.substring(0, colon), problem.substring(colon + 2));
    }
}
