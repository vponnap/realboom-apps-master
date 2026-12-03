package com.matrimonial.api.exception;

import com.matrimonial.api.dto.ErrorResponse;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private final MessageSource messageSource;

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApiException(ApiException ex) {
        log.warn("Business exception: {} - {}", ex.getErrorCode(), ex.getMessage());
        String translatedMessage = messageSource.getMessage(
                ex.getMessageKey(), ex.getMessageArgs(), ex.getMessage(), LocaleContextHolder.getLocale());
        return ResponseEntity.status(ex.getHttpStatus())
                .body(baseBody(ex.getHttpStatus(), ex.getErrorCode(), translatedMessage));
    }

    /** A platform service this app depends on (DMS, payments, ...) is down: say so (503) instead of failing with a 500. */
    @ExceptionHandler(com.railcab.resilient.DownstreamUnavailableException.class)
    public ResponseEntity<ErrorResponse> handleDownstreamUnavailable(com.railcab.resilient.DownstreamUnavailableException ex) {
        log.warn("Downstream unavailable: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(baseBody(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                "A service this request depends on is temporarily unavailable. Please try again shortly."));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = new HashMap<>();
        ex.getBindingResult().getAllErrors().forEach(error -> {
            String field = ((FieldError) error).getField();
            fieldErrors.put(field, error.getDefaultMessage());
        });
        ErrorResponse body = baseBody(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", translate("VALIDATION_ERROR", "Validation failed"));
        body.setFieldErrors(fieldErrors);
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolation(ConstraintViolationException ex) {
        return ResponseEntity.badRequest().body(toValidationErrorResponse(ex));
    }

    /**
     * A ConstraintViolationException raised by Hibernate's automatic pre-persist/pre-update
     * validation (or Mongo's ValidatingMongoEventListener, on the mongo profile) surfaces here
     * wrapped in TransactionSystemException when the entity save is its own transaction and the
     * violation is only discovered at flush/commit time - it never reaches the handler above
     * directly. This is a defense-in-depth safety net (real API input is already rejected earlier
     * by @Valid DTOs), but if it ever does fire, it must still come back as a clean 400, not a
     * generic 500 that leaks nothing useful and hides what actually happened.
     */
    @ExceptionHandler(TransactionSystemException.class)
    public ResponseEntity<ErrorResponse> handleTransactionSystemException(TransactionSystemException ex) {
        Throwable rootCause = NestedExceptionUtils.getMostSpecificCause(ex);
        if (rootCause instanceof ConstraintViolationException constraintViolationException) {
            log.warn("Entity failed validation at persist time: {}", constraintViolationException.getMessage());
            return ResponseEntity.badRequest().body(toValidationErrorResponse(constraintViolationException));
        }

        log.error("Unhandled transaction failure", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(baseBody(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", translate("INTERNAL_ERROR", "Internal server error")));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleMaxUploadSizeExceeded(MaxUploadSizeExceededException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(baseBody(HttpStatus.BAD_REQUEST, "INVALID_PHOTO", translate("INVALID_PHOTO.tooLarge", "Photo must not exceed 5MB")));
    }

    /**
     * Access denials raised inside the MVC dispatch (e.g. from a service-level authorization check) never reach
     * RestAccessDeniedHandler, which only covers URL-level authorizeHttpRequests() denials, so they are mapped here to
     * the same 403 response. Role and privilege checks for staff and agent endpoints are enforced at the API gateway.
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(baseBody(HttpStatus.FORBIDDEN, "ACCESS_DENIED", translate("ACCESS_DENIED", "You do not have permission to access this resource")));
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ErrorResponse> handleBadCredentials(BadCredentialsException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(baseBody(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", translate("INVALID_CREDENTIALS", "Invalid email or password")));
    }

    /** A body that cannot be read (malformed JSON, an unknown enum value such as a payment mode) is the caller's mistake: 400, not 500. */
    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableBody(org.springframework.http.converter.HttpMessageNotReadableException ex) {
        log.warn("Unreadable request body: {}", ex.getMessage());
        return ResponseEntity.badRequest().body(baseBody(HttpStatus.BAD_REQUEST, "INVALID_REQUEST_BODY",
                translate("INVALID_REQUEST_BODY", "The request body is malformed or has an unsupported value")));
    }

    /** A query or path parameter of the wrong type (an unknown enum value such as {@code source=FRIEND}) is the caller's mistake: 400, not 500. */
    @ExceptionHandler(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleParameterTypeMismatch(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException ex) {
        log.warn("Invalid value for request parameter {}", ex.getName());
        return ResponseEntity.badRequest().body(baseBody(HttpStatus.BAD_REQUEST, "INVALID_REQUEST_PARAMETER",
                translate("INVALID_REQUEST_PARAMETER", "A request parameter has an unsupported value")));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneric(Exception ex) {
        log.error("Unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(baseBody(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", translate("INTERNAL_ERROR", "Internal server error")));
    }

    private ErrorResponse toValidationErrorResponse(ConstraintViolationException ex) {
        Map<String, String> fieldErrors = new HashMap<>();
        for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
            String path = violation.getPropertyPath().toString();
            // "ensureId.arg0.fullName" for method-parameter validation vs "fullName" for a plain
            // bean validation - keep only the last segment so the client always sees the field name.
            String field = path.contains(".") ? path.substring(path.lastIndexOf('.') + 1) : path;
            fieldErrors.put(field, violation.getMessage());
        }
        ErrorResponse body = baseBody(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", translate("VALIDATION_ERROR", "Validation failed"));
        body.setFieldErrors(fieldErrors);
        return body;
    }

    private String translate(String key, String fallback) {
        return messageSource.getMessage(key, null, fallback, LocaleContextHolder.getLocale());
    }

    private ErrorResponse baseBody(HttpStatus status, String errorCode, String message) {
        return ErrorResponse.builder()
                .timestamp(Instant.now())
                .status(status.value())
                .errorCode(errorCode)
                .message(message)
                .build();
    }
}
