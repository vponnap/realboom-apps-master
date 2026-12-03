package com.railcab.config.workspace.adapter.in.web;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.railcab.config.common.CommonResponseObject;
import com.railcab.config.common.FieldValidationError;
import com.railcab.config.workspace.domain.WorkspaceAccessDeniedException;
import com.railcab.config.workspace.domain.WorkspaceNotFoundException;
import com.railcab.config.workspace.domain.WorkspaceTenantRequiredException;
import com.railcab.config.workspace.domain.WorkspaceValidationException;

/** Maps the workspace domain exceptions to the standard envelope (400 with field errors, 403, 404). */
@RestControllerAdvice(assignableTypes = WorkspaceController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class WorkspaceExceptionHandler {

    @ExceptionHandler(WorkspaceValidationException.class)
    public ResponseEntity<CommonResponseObject> invalid(WorkspaceValidationException ex) {
        return ResponseEntity.badRequest().body(CommonResponseObject.validationFailure(
                ex.getProblems().stream().map(WorkspaceExceptionHandler::toError).toList()));
    }

    @ExceptionHandler(WorkspaceNotFoundException.class)
    public ResponseEntity<CommonResponseObject> notFound(WorkspaceNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(CommonResponseObject.failure(ex.getMessage()));
    }

    @ExceptionHandler({WorkspaceAccessDeniedException.class, WorkspaceTenantRequiredException.class})
    public ResponseEntity<CommonResponseObject> forbidden(RuntimeException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(CommonResponseObject.failure(ex.getMessage()));
    }

    private static FieldValidationError toError(String problem) {
        int colon = problem.indexOf(": ");
        return colon < 0 ? new FieldValidationError("item", problem)
                : new FieldValidationError(problem.substring(0, colon), problem.substring(colon + 2));
    }
}
