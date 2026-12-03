package com.railcab.config.qa.adapter.in.web;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.railcab.config.common.CommonResponseObject;
import com.railcab.config.common.FieldValidationError;
import com.railcab.config.qa.domain.QaConflictException;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaDocumentNotFoundException;
import com.railcab.config.qa.domain.QaEndpointNotFoundException;
import com.railcab.config.qa.domain.QaRunNotFoundException;
import com.railcab.config.qa.domain.QaStudioCaseNotFoundException;
import com.railcab.config.qa.domain.QaTestCaseNotFoundException;
import com.railcab.config.qa.domain.QaTestSetNotFoundException;
import com.railcab.config.qa.domain.QaTriggerDisabledException;
import com.railcab.config.qa.domain.QaTriggerUnavailableException;
import com.railcab.config.qa.domain.QaValidationException;

/** Maps the QA domain exceptions to the standard envelope (400 with field errors, 404, 409, 503). */
@RestControllerAdvice(assignableTypes = {QaController.class, QaDashboardController.class, QaTestSetController.class,
        QaEndpointController.class, QaStudioCaseController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
public class QaExceptionHandler {

    @ExceptionHandler(QaValidationException.class)
    public ResponseEntity<CommonResponseObject> invalid(QaValidationException ex) {
        return ResponseEntity.badRequest().body(CommonResponseObject.validationFailure(
                ex.getProblems().stream().map(QaExceptionHandler::toError).toList()));
    }

    @ExceptionHandler({QaRunNotFoundException.class, QaDocumentNotFoundException.class, QaTestCaseNotFoundException.class,
            QaTestSetNotFoundException.class, QaEndpointNotFoundException.class,
            QaStudioCaseNotFoundException.class})
    public ResponseEntity<CommonResponseObject> notFound(RuntimeException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(CommonResponseObject.failure(ex.getMessage()));
    }

    @ExceptionHandler(QaConflictException.class)
    public ResponseEntity<CommonResponseObject> conflict(QaConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(CommonResponseObject.failure(ex.getMessage()));
    }

    @ExceptionHandler({QaTriggerDisabledException.class, QaTriggerUnavailableException.class})
    public ResponseEntity<CommonResponseObject> unavailable(RuntimeException ex) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(CommonResponseObject.failure(ex.getMessage()));
    }

    private static FieldValidationError toError(String problem) {
        int colon = problem.indexOf(": ");
        return colon < 0 ? new FieldValidationError(QaConstants.DEFAULT_FIELD, problem)
                : new FieldValidationError(problem.substring(0, colon), problem.substring(colon + 2));
    }
}
