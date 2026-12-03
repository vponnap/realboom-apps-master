package com.rider.onboardingservice.exception;

import com.rider.onboardingservice.dto.ResponseObject;
import com.rider.onboardingservice.integration.workflow.WorkflowIntegrationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

/** Ported from Rider_PricingService's exception.GlobalExceptionHandler pattern, using the AdminAPI-shaped ResponseObject envelope. */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ResponseObject> handleValidationException(MethodArgumentNotValidException ex) {
        String errorMsg = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .collect(Collectors.joining(", "));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ResponseObject.error(errorMsg));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ResponseObject> handleMessageNotReadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ResponseObject.error("Request body is missing or malformed."));
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ResponseObject> handleConflictException(ConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ResponseObject.error(ex.getMessage()));
    }

    @ExceptionHandler(BadGatewayException.class)
    public ResponseEntity<ResponseObject> handleBadGatewayException(BadGatewayException ex) {
        // BadGatewayException is raised for several upstream services (Rider_WorkflowService,
        // Rider_DMS, ...) -- the message already says which one, so don't name one here.
        log.warn("Upstream service call failed: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(ResponseObject.error(ex.getMessage()));
    }

    @ExceptionHandler(com.railcab.resilient.DownstreamUnavailableException.class)
    public ResponseEntity<ResponseObject> handleDownstreamUnavailable(com.railcab.resilient.DownstreamUnavailableException ex) {
        log.warn("Downstream unavailable: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ResponseObject.error("A required service is temporarily unavailable. Please try again shortly."));
    }

    @ExceptionHandler(com.rider.onboardingservice.vehicletype.application.VehicleTypeCatalogUnavailableException.class)
    public ResponseEntity<ResponseObject> handleVehicleTypesUnavailable(
            com.rider.onboardingservice.vehicletype.application.VehicleTypeCatalogUnavailableException ex) {
        log.warn("Vehicle types unavailable: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(ResponseObject.error(
                com.rider.onboardingservice.vehicletype.application.VehicleTypeOptionsConstants.MSG_UNAVAILABLE));
    }

    @ExceptionHandler(WorkflowIntegrationException.class)
    public ResponseEntity<ResponseObject> handleWorkflowIntegrationException(WorkflowIntegrationException ex) {
        log.error("Workflow integration failure: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(ResponseObject.error(ex.getMessage()));
    }

    @ExceptionHandler(SelfRegistrationException.class)
    public ResponseEntity<ResponseObject> handleSelfRegistrationException(SelfRegistrationException ex) {
        return ResponseEntity.status(ex.getStatus()).body(ResponseObject.error(ex.getMessage(), ex.getErrorCode()));
    }

    @ExceptionHandler(OnboardingException.class)
    public ResponseEntity<ResponseObject> handleOnboardingException(OnboardingException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ResponseObject.error(ex.getMessage()));
    }

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ResponseObject> handleNotFoundException(NotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ResponseObject.error(ex.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ResponseObject> handleIllegalArgumentException(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ResponseObject.error(ex.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ResponseObject> handleGenericException(Exception ex) {
        log.error("Unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ResponseObject.error("An unexpected error occurred. Please try again."));
    }
}
