package com.rider.pricingservice.exception;

import com.rider.pricingservice.dto.ResponseObject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

/** Ported from the monolith's shared.exception.GlobalExceptionHandler pattern. */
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

    @ExceptionHandler(PricingException.class)
    public ResponseEntity<ResponseObject> handlePricingException(PricingException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ResponseObject.builder()
                .status(false).object(null).errorMsg(ex.getMessage()).build());
    }

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ResponseObject> handleNotFoundException(NotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ResponseObject.builder()
                .status(false).object(null).errorMsg(ex.getMessage()).build());
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ResponseObject> handleForbiddenException(ForbiddenException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ResponseObject.builder()
                .status(false).object(null).errorMsg(ex.getMessage()).build());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ResponseObject> handleIllegalArgumentException(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ResponseObject.builder()
                .status(false).object(null).errorMsg(ex.getMessage()).build());
    }

    /**
     * Errors the framework raises for a request that never reaches a controller: an unknown path (404), a known path with the wrong
     * method (405), an unsupported or unacceptable content type (415, 406), a missing or mistyped parameter (400). They are the
     * caller's mistake, so they get their own status and a fixed message instead of the 500 of the catch-all below.
     */
    @ExceptionHandler({
            org.springframework.web.servlet.resource.NoResourceFoundException.class,
            org.springframework.web.servlet.NoHandlerFoundException.class,
            org.springframework.web.HttpRequestMethodNotSupportedException.class,
            org.springframework.web.HttpMediaTypeNotSupportedException.class,
            org.springframework.web.HttpMediaTypeNotAcceptableException.class,
            org.springframework.web.bind.MissingServletRequestParameterException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ResponseObject> handleFrameworkRequestError(Exception ex) {
        HttpStatus status = frameworkStatusOf(ex);
        log.debug("Request refused with {}: {}", status.value(), ex.getClass().getSimpleName());
        return ResponseEntity.status(status).body(ResponseObject.builder()
                .status(false).object(null).errorMsg(frameworkMessageOf(status)).build());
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

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ResponseObject> handleGenericException(Exception ex) {
        log.error("Unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ResponseObject.builder()
                .status(false).object(null).errorMsg("An unexpected error occurred. Please try again.").build());
    }
}
