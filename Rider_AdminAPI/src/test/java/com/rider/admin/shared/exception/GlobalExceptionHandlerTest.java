package com.rider.admin.shared.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.validation.ConstraintViolationException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import com.rider.admin.shared.dto.ResponseObject;

/** The one place errors become the standard envelope: status code, message and error code, and no internals leaked. */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void aBusinessExceptionKeepsItsStatusMessageAndCode() {
        ResponseEntity<ResponseObject> response =
                handler.handleriderException(new riderException("No such ride", HttpStatus.NOT_FOUND, "RIDE_404"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().isStatus()).isFalse();
        assertThat(response.getBody().getMessage()).isEqualTo("No such ride");
        assertThat(response.getBody().getErrorCode()).isEqualTo("RIDE_404");
    }

    @Test
    void validationErrorsAreReturnedPerField() throws Exception {
        BindingResult binding = mock(BindingResult.class);
        when(binding.getAllErrors()).thenReturn(List.of(
                new FieldError("req", "name", "must not be blank"),
                new FieldError("req", "phone", "invalid number")));
        MethodArgumentNotValidException ex = mock(MethodArgumentNotValidException.class);
        when(ex.getBindingResult()).thenReturn(binding);

        ResponseEntity<ResponseObject> response = handler.handleValidation(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getErrorCode()).isEqualTo("VALIDATION_ERROR");
        assertThat(response.getBody().getMessage()).isEqualTo("Validation failed");
        @SuppressWarnings("unchecked")
        Map<String, String> errors = (Map<String, String>) response.getBody().getData();
        assertThat(errors).containsEntry("name", "must not be blank").containsEntry("phone", "invalid number");
    }

    @Test
    void aConstraintViolationIsABadRequest() {
        ResponseEntity<ResponseObject> response =
                handler.handleConstraintViolation(new ConstraintViolationException("size must be at most 100", Set.of()));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getErrorCode()).isEqualTo("VALIDATION_ERROR");
        assertThat(response.getBody().getMessage()).isEqualTo("size must be at most 100");
    }

    @Test
    void accessDeniedIsForbiddenWithoutTheReason() {
        ResponseEntity<ResponseObject> response =
                handler.handleAccessDenied(new AccessDeniedException("missing privilege FINANCE_MANAGE"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody().getMessage()).isEqualTo("Access denied");
        assertThat(response.getBody().getErrorCode()).isEqualTo("FORBIDDEN");
    }

    @Test
    void badCredentialsAreUnauthorizedWithAGenericMessage() {
        ResponseEntity<ResponseObject> response =
                handler.handleBadCredentials(new BadCredentialsException("user admin@x not found"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().getMessage()).isEqualTo("Invalid credentials");
        assertThat(response.getBody().getErrorCode()).isEqualTo("UNAUTHORIZED");
    }

    @Test
    void anUnexpectedErrorNeverLeaksItsDetails() {
        ResponseEntity<ResponseObject> response =
                handler.handleGeneric(new IllegalStateException("jdbc:postgresql://db:5432 password=secret"), request());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody().getMessage()).isEqualTo("Internal server error");
        assertThat(response.getBody().getErrorCode()).isEqualTo("INTERNAL_ERROR");
        assertThat(response.getBody().getMessage()).doesNotContain("secret");
    }

    private static jakarta.servlet.http.HttpServletRequest request() {
        jakarta.servlet.http.HttpServletRequest request = mock(jakarta.servlet.http.HttpServletRequest.class);
        when(request.getMethod()).thenReturn("GET");
        when(request.getRequestURI()).thenReturn("/api/v1/admin/dashboard/rides-trend");
        return request;
    }

    @Test
    void aDownstreamOutageThatEscapesIsA503WithAFixedMessage() {
        ResponseEntity<ResponseObject> response = handler.handleDownstreamUnavailable(new com.railcab.resilient.DownstreamUnavailableException(
                "ride-service", com.railcab.resilient.DownstreamUnavailableException.Reason.CIRCUIT_OPEN, new RuntimeException("jdbc:secret")));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody().getErrorCode()).isEqualTo("SERVICE_UNAVAILABLE");
        assertThat(response.getBody().getMessage()).doesNotContain("secret");
    }

    @Test
    void aBadParameterValueIsA400NotA500() {
        ResponseEntity<ResponseObject> response = handler.handleFrameworkRequestError(
                new org.springframework.web.method.annotation.MethodArgumentTypeMismatchException("abc", Integer.class, "days", null, new NumberFormatException("abc")));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getErrorCode()).isEqualTo("BAD_REQUEST");
    }

    @Test
    void anUnknownPathIsA404AndTheWrongMethodIsA405() {
        ResponseEntity<ResponseObject> missing = handler.handleFrameworkRequestError(
                new org.springframework.web.servlet.NoHandlerFoundException("GET", "/api/v1/admin/nothing", new org.springframework.http.HttpHeaders()));
        ResponseEntity<ResponseObject> wrongMethod = handler.handleFrameworkRequestError(
                new org.springframework.web.HttpRequestMethodNotSupportedException("DELETE", List.of("GET")));

        assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(wrongMethod.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
        assertThat(wrongMethod.getBody().getMessage()).doesNotContain("DELETE").doesNotContain("com.");
    }
}
