package com.railcab.franchise.common;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.SaleRefusedException;
import com.railcab.franchise.domain.eventtype.EventTypeConstants;
import com.railcab.franchise.domain.eventtype.UnknownEventTypeException;
import com.railcab.resilient.DownstreamUnavailableException;

import jakarta.validation.ConstraintViolationException;

/** Turns every failure into the {@link CommonResponseObject} envelope; never leaks stack traces, SQL or class names. */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** A business rule: the kind decides the status, the message is written for the person who asked. */
    @ExceptionHandler(FranchiseException.class)
    public ResponseEntity<CommonResponseObject> handleFranchise(FranchiseException ex) {
        HttpStatus status = switch (ex.kind()) {
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
            case INVALID -> HttpStatus.BAD_REQUEST;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
        };
        return ResponseEntity.status(status).body(CommonResponseObject.failure(ex.getMessage(), ex.kind().name()));
    }

    /** An event type the catalog does not know (or has switched off): 400 {@code UNKNOWN_EVENT_TYPE}, so callers can tell it apart. */
    @ExceptionHandler(UnknownEventTypeException.class)
    public ResponseEntity<CommonResponseObject> handleUnknownEventType(UnknownEventTypeException ex) {
        return ResponseEntity.badRequest().body(CommonResponseObject.failure(ex.getMessage(), EventTypeConstants.UNKNOWN_EVENT_TYPE_CODE));
    }

    /**
     * The wallet refused a sale for good (the payer cannot pay, or their wallet is frozen): 409 {@code SALE_REFUSED}, with the wallet's
     * code in the message. The ledger event has been reversed; the caller fails the sale instead of retrying.
     */
    @ExceptionHandler(SaleRefusedException.class)
    public ResponseEntity<CommonResponseObject> handleSaleRefused(SaleRefusedException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(CommonResponseObject.failure(ex.getMessage(), CommonConstants.SALE_REFUSED_ERROR_CODE));
    }

    /** UAM or another downstream is down or too slow: an outage, not a bad request. */
    @ExceptionHandler(DownstreamUnavailableException.class)
    public ResponseEntity<CommonResponseObject> handleDownstream(DownstreamUnavailableException ex) {
        log.warn("Downstream unavailable: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(CommonResponseObject.failure(
                CommonConstants.DOWNSTREAM_UNAVAILABLE_MESSAGE, CommonConstants.DOWNSTREAM_UNAVAILABLE_CODE));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<CommonResponseObject> handleValidation(MethodArgumentNotValidException ex) {
        List<FieldValidationError> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldValidationError(error.getField(), error.getDefaultMessage()))
                .toList();
        return ResponseEntity.badRequest().body(CommonResponseObject.validationFailure(errors));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<CommonResponseObject> handleConstraintViolation(ConstraintViolationException ex) {
        List<FieldValidationError> errors = ex.getConstraintViolations().stream()
                .map(v -> new FieldValidationError(v.getPropertyPath().toString(), v.getMessage()))
                .toList();
        return ResponseEntity.badRequest().body(CommonResponseObject.validationFailure(errors));
    }

    @ExceptionHandler(RequestValidationException.class)
    public ResponseEntity<CommonResponseObject> handleRequestValidation(RequestValidationException ex) {
        return ResponseEntity.badRequest().body(CommonResponseObject.validationFailure(ex.getErrors()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<CommonResponseObject> handleIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(CommonResponseObject.failure(ex.getMessage()));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class, MissingRequestHeaderException.class})
    public ResponseEntity<CommonResponseObject> handleBadInput(Exception ex) {
        return ResponseEntity.badRequest().body(CommonResponseObject.failure(CommonConstants.MALFORMED_INPUT_MESSAGE));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<CommonResponseObject> handleMethod(HttpRequestMethodNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(CommonResponseObject.failure(CommonConstants.METHOD_NOT_ALLOWED_MESSAGE));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<CommonResponseObject> handleMediaType(HttpMediaTypeNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE).body(CommonResponseObject.failure(CommonConstants.UNSUPPORTED_MEDIA_TYPE_MESSAGE));
    }

    @ExceptionHandler({NoResourceFoundException.class, org.springframework.web.servlet.NoHandlerFoundException.class})
    public ResponseEntity<CommonResponseObject> handleNotFound(Exception ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(CommonResponseObject.failure(CommonConstants.NOT_FOUND_MESSAGE));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<CommonResponseObject> handleAny(Exception ex) {
        log.error("Unhandled exception while processing request", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(CommonResponseObject.failure(CommonConstants.UNEXPECTED_ERROR_MESSAGE));
    }
}
