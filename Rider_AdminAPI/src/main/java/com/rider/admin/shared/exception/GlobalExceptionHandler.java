package com.rider.admin.shared.exception;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.admin.shared.dto.ResponseObject;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(riderException.class)
    public ResponseEntity<ResponseObject> handleriderException(riderException ex) {
        log.warn("Business exception: {} - {}", ex.getErrorCode(), ex.getMessage());
        return ResponseEntity.status(ex.getHttpStatus())
                .body(ResponseObject.error(ex.getMessage(), ex.getErrorCode()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ResponseObject> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getAllErrors().forEach(e -> {
            String field = ((FieldError) e).getField();
            errors.put(field, e.getDefaultMessage());
        });
        ResponseObject response = ResponseObject.error("Validation failed", "VALIDATION_ERROR");
        response.setData(errors);
        return ResponseEntity.badRequest().body(response);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ResponseObject> handleConstraintViolation(ConstraintViolationException ex) {
        return ResponseEntity.badRequest().body(ResponseObject.error(ex.getMessage(), "VALIDATION_ERROR"));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ResponseObject> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ResponseObject.error("Access denied", "FORBIDDEN"));
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ResponseObject> handleBadCredentials(BadCredentialsException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ResponseObject.error("Invalid credentials", "UNAUTHORIZED"));
    }

    /**
     * A sibling service gave no answer (timeout, retries exhausted, breaker open) and the call site did not translate it: still a 503 the
     * admin UI can show, never a bare 500. The service is named in the log, not in the response.
     */
    @ExceptionHandler(DownstreamUnavailableException.class)
    public ResponseEntity<ResponseObject> handleDownstreamUnavailable(DownstreamUnavailableException ex) {
        log.warn("Downstream unavailable: {} ({})", ex.downstream(), ex.reason());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ResponseObject.error(FrameworkErrorMessages.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE"));
    }

    /**
     * Errors the framework raises for a request that never reaches a controller or cannot be read by it: an unknown path (404), a known
     * path with the wrong method (405), an unsupported or unacceptable content type (415, 406), a missing, mistyped or unreadable
     * parameter or body (400). They are the caller's mistake, so they get their own status and a fixed message instead of a 500.
     */
    @ExceptionHandler({
            org.springframework.web.servlet.resource.NoResourceFoundException.class,
            org.springframework.web.servlet.NoHandlerFoundException.class,
            org.springframework.web.HttpRequestMethodNotSupportedException.class,
            org.springframework.web.HttpMediaTypeNotSupportedException.class,
            org.springframework.web.HttpMediaTypeNotAcceptableException.class,
            org.springframework.web.bind.MissingServletRequestParameterException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.http.converter.HttpMessageNotReadableException.class})
    public ResponseEntity<ResponseObject> handleFrameworkRequestError(Exception ex) {
        HttpStatus status = frameworkStatusOf(ex);
        log.debug("Request refused with {}: {}", status.value(), ex.getClass().getSimpleName());
        return ResponseEntity.status(status).body(ResponseObject.error(frameworkMessageOf(status), status.name()));
    }

    private static HttpStatus frameworkStatusOf(Exception ex) {
        if (ex instanceof org.springframework.web.ErrorResponse errorResponse) {
            HttpStatus resolved = HttpStatus.resolve(errorResponse.getStatusCode().value());
            if (resolved != null) {
                return resolved;
            }
        }
        return HttpStatus.BAD_REQUEST;
    }

    private static String frameworkMessageOf(HttpStatus status) {
        return switch (status) {
            case NOT_FOUND -> FrameworkErrorMessages.NOT_FOUND;
            case METHOD_NOT_ALLOWED -> FrameworkErrorMessages.METHOD_NOT_ALLOWED;
            case UNSUPPORTED_MEDIA_TYPE -> FrameworkErrorMessages.UNSUPPORTED_MEDIA_TYPE;
            case NOT_ACCEPTABLE -> FrameworkErrorMessages.NOT_ACCEPTABLE;
            default -> FrameworkErrorMessages.BAD_REQUEST;
        };
    }

    /** The last resort. The request (method and path, never the query string or body) is logged once with the cause so a failure can be found. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ResponseObject> handleGeneric(Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception on {} {}", request.getMethod(), request.getRequestURI(), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ResponseObject.error("Internal server error", "INTERNAL_ERROR"));
    }
}
