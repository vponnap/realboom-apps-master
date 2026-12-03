package com.railcab.wallet.common;

import com.railcab.wallet.application.StaleVersionException;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Clock;
import java.util.List;

import static com.railcab.wallet.common.CommonConstants.*;

/**
 * Turns every failure into the {@link CommonResponseObject} envelope with the contract error code. Never leaks stack
 * traces, SQL or class names.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final Clock clock;

    public GlobalExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    /**
     * @param code contract error code
     * @return the HTTP status of the code (see README "Errors")
     */
    public static HttpStatus statusOf(WalletErrorCode code) {
        return switch (code) {
            case VALIDATION_ERROR, IDEMPOTENCY_KEY_REQUIRED, TENANT_REQUIRED -> HttpStatus.BAD_REQUEST;
            case FORBIDDEN, APP_NOT_GRANTED -> HttpStatus.FORBIDDEN;
            case NOT_FOUND, CUSTOMER_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case INSUFFICIENT_BALANCE, ACCOUNT_FROZEN, APP_NOT_ENABLED, IDEMPOTENCY_CONFLICT, HOLD_NOT_OPEN,
                 LIMIT_EXCEEDED, PURCHASE_DISABLED, APPROVAL_REQUIRED, PERIOD_CLOSED, FOUR_EYES_REQUIRED, TREASURY_EXHAUSTED, BUSY, FLOAT_LIMIT_EXCEEDED,
                 SALE_NOT_PENDING, PAYOUT_STATE -> HttpStatus.CONFLICT;
            case DOWNSTREAM_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            case STATEMENT_TOO_LARGE -> HttpStatus.valueOf(CONTENT_TOO_LARGE_STATUS);
        };
    }

    @ExceptionHandler(StaleVersionException.class)
    public ResponseEntity<CommonResponseObject> handleStale(StaleVersionException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(failure(ex.getMessage(), ex.errorCode()));
    }

    @ExceptionHandler(WalletDomainException.class)
    public ResponseEntity<CommonResponseObject> handleDomain(WalletDomainException ex) {
        return ResponseEntity.status(statusOf(ex.errorCode())).body(failure(ex.getMessage(), ex.errorCode()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<CommonResponseObject> handleValidation(MethodArgumentNotValidException ex) {
        List<FieldValidationError> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> new FieldValidationError(e.getField(), e.getDefaultMessage())).toList();
        return ResponseEntity.badRequest().body(CommonResponseObject.validationFailure(VALIDATION_FAILED, errors,
                WalletErrorCode.VALIDATION_ERROR.name(), clock.instant()));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<CommonResponseObject> handleConstraint(ConstraintViolationException ex) {
        List<FieldValidationError> errors = ex.getConstraintViolations().stream()
                .map(v -> new FieldValidationError(v.getPropertyPath().toString(), v.getMessage())).toList();
        return ResponseEntity.badRequest().body(CommonResponseObject.validationFailure(VALIDATION_FAILED, errors,
                WalletErrorCode.VALIDATION_ERROR.name(), clock.instant()));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class})
    public ResponseEntity<CommonResponseObject> handleBadInput(Exception ex) {
        return ResponseEntity.badRequest().body(failure(MALFORMED_INPUT, WalletErrorCode.VALIDATION_ERROR));
    }

    @ExceptionHandler(ConcurrencyFailureException.class)
    public ResponseEntity<CommonResponseObject> handleConcurrency(ConcurrencyFailureException ex) {
        log.info("wallet.request.concurrent-change reason={}", ex.getClass().getSimpleName());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(failure(CONCURRENT_CHANGE, WalletErrorCode.VALIDATION_ERROR));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<CommonResponseObject> handleIntegrity(DataIntegrityViolationException ex) {
        // a database constraint (the last line of defence) refused the change; the detail stays in the log
        log.warn("wallet.request.constraint-violation reason={}", ex.getMostSpecificCause().getClass().getSimpleName());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(failure(CONFLICT, WalletErrorCode.VALIDATION_ERROR));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<CommonResponseObject> handleMethod(HttpRequestMethodNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(failure(METHOD_NOT_ALLOWED, WalletErrorCode.VALIDATION_ERROR));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<CommonResponseObject> handleMediaType(HttpMediaTypeNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .body(failure(UNSUPPORTED_MEDIA_TYPE, WalletErrorCode.VALIDATION_ERROR));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<CommonResponseObject> handleNotFound(NoResourceFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(failure(NOT_FOUND, WalletErrorCode.NOT_FOUND));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<CommonResponseObject> handleAny(Exception ex) {
        log.error("wallet.request.unhandled", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(CommonResponseObject.failure(UNEXPECTED, null, clock.instant()));
    }

    private CommonResponseObject failure(String message, WalletErrorCode code) {
        return CommonResponseObject.failure(message, code.name(), clock.instant());
    }
}
