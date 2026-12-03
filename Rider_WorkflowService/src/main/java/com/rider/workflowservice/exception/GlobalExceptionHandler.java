package com.rider.workflowservice.exception;

import com.rider.workflowservice.dto.ResponseObject;
import lombok.extern.slf4j.Slf4j;
import org.flowable.common.engine.api.FlowableIllegalArgumentException;
import org.flowable.common.engine.api.FlowableObjectNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

/**
 * Ported from Rider_PricingService's exception.GlobalExceptionHandler, plus mappings for
 * Flowable's own exceptions so a bad/unknown processKey or taskId maps to a clean 404/400
 * JSON body instead of a raw 500 with an engine stack trace leaking out.
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ResponseObject> handleValidationException(MethodArgumentNotValidException ex) {
        String errorMsg = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .collect(Collectors.joining(", "));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ResponseObject.builder()
                .status(false).object(null).errorMsg(errorMsg).build());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ResponseObject> handleMessageNotReadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ResponseObject.builder()
                .status(false).object(null).errorMsg("Request body is missing or malformed.").build());
    }

    @ExceptionHandler(WorkflowException.class)
    public ResponseEntity<ResponseObject> handleWorkflowException(WorkflowException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ResponseObject.builder()
                .status(false).object(null).errorMsg(ex.getMessage()).build());
    }

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ResponseObject> handleNotFoundException(NotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ResponseObject.builder()
                .status(false).object(null).errorMsg(ex.getMessage()).build());
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ResponseObject> handleConflict(ConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ResponseObject.builder()
                .status(false).object(null).errorMsg(ex.getMessage()).build());
    }

    @ExceptionHandler(BadGatewayException.class)
    public ResponseEntity<ResponseObject> handleBadGateway(BadGatewayException ex) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(ResponseObject.builder()
                .status(false).object(null).errorMsg(ex.getMessage()).build());
    }

    /** A service this one needs (UAM, the document store) could not answer in time: say so rather than guess. */
    @ExceptionHandler(com.railcab.resilient.DownstreamUnavailableException.class)
    public ResponseEntity<ResponseObject> handleDownstreamUnavailable(com.railcab.resilient.DownstreamUnavailableException ex) {
        log.warn("Downstream unavailable: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(ResponseObject.builder()
                .status(false).object(null)
                .errorMsg("A service this request depends on (" + ex.downstream() + ") is temporarily unavailable. Please try again shortly.")
                .build());
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ResponseObject> handleForbiddenException(ForbiddenException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ResponseObject.builder()
                .status(false).object(null).errorMsg(ex.getMessage()).build());
    }

    // Thrown by RuntimeService.startProcessInstanceByKey when processKey isn't deployed, and by
    // TaskService.complete when taskId doesn't exist (never created) or (transitively, via the
    // same lookup-then-act pattern the engine uses) has already moved past that task.
    @ExceptionHandler(FlowableObjectNotFoundException.class)
    public ResponseEntity<ResponseObject> handleFlowableObjectNotFound(FlowableObjectNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ResponseObject.builder()
                .status(false).object(null).errorMsg(ex.getMessage()).build());
    }

    // Thrown by TaskService.complete (and other engine APIs) for things like completing a task
    // whose required form variables weren't supplied, or other engine-level bad-input cases.
    @ExceptionHandler(FlowableIllegalArgumentException.class)
    public ResponseEntity<ResponseObject> handleFlowableIllegalArgument(FlowableIllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ResponseObject.builder()
                .status(false).object(null).errorMsg(ex.getMessage()).build());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ResponseObject> handleIllegalArgumentException(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ResponseObject.builder()
                .status(false).object(null).errorMsg(ex.getMessage()).build());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ResponseObject> handleGenericException(Exception ex) {
        log.error("Unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ResponseObject.builder()
                .status(false).object(null).errorMsg("An unexpected error occurred. Please try again.").build());
    }
}
