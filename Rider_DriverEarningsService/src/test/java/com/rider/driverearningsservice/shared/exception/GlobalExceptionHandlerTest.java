package com.rider.driverearningsservice.shared.exception;

import com.railcab.resilient.DownstreamUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void validationErrorsAreListedAs400() throws Exception {
        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(new Object(), "req");
        binding.addError(new FieldError("req", "bankName", "must not be blank"));
        binding.addError(new FieldError("req", "ifscCode", "must not be blank"));
        MethodParameter mp = new MethodParameter(String.class.getMethod("length"), -1);
        var res = handler.handleValidationException(new MethodArgumentNotValidException(mp, binding));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(res.getBody().error()).isEqualTo("bankName: must not be blank, ifscCode: must not be blank");
    }

    @Test
    void malformedBodyIs400WithoutLeakingDetail() {
        var res = handler.handleMessageNotReadable(
                new HttpMessageNotReadableException("com.secret.Internal broke", mock(HttpInputMessage.class)));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(res.getBody().error()).doesNotContain("secret");
    }

    @Test
    void missingOrInvalidRequestParametersAre400() {
        var missing = handler.handleMissingParameter(
                new org.springframework.web.bind.MissingServletRequestParameterException("weekStart", "LocalDate"));
        assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(missing.getBody().error()).isEqualTo("Required parameter 'weekStart' is missing.");

        var invalid = handler.handleParameterTypeMismatch(
                new org.springframework.web.method.annotation.MethodArgumentTypeMismatchException(
                        "not-a-date", java.time.LocalDate.class, "weekStart", null, new IllegalArgumentException("bad")));
        assertThat(invalid.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(invalid.getBody().error()).isEqualTo("Parameter 'weekStart' has an invalid value.");
    }

    @Test
    void domainNotFoundAndUpstreamMapping() {
        assertThat(handler.handleDriverEarningsServiceException(new DriverEarningsServiceException("bad")).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        var nf = handler.handleNotFoundException(new NotFoundException("nope"));
        assertThat(nf.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(nf.getBody().error()).isEqualTo("nope");
        var up = handler.handleUpstreamServiceException(new UpstreamServiceException("down"));
        assertThat(up.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(up.getBody().error()).isEqualTo("down");
    }

    @Test
    void downstreamUnavailableIs503WithRetryAfter() {
        var res = handler.handleDownstreamUnavailable(
                new DownstreamUnavailableException("ride-service", DownstreamUnavailableException.Reason.CIRCUIT_OPEN, null));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(res.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("5");
    }

    @Test
    void authAndAccessErrors() {
        assertThat(handler.handleAuthenticationException(new BadCredentialsException("x")).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        var denied = handler.handleAccessDeniedException(new AccessDeniedException("mine only"));
        assertThat(denied.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(denied.getBody().error()).isEqualTo("mine only");
    }

    @Test
    void unexpectedErrorsAreGeneric500() {
        var res = handler.handleGenericException(new IllegalStateException("SQL leak"));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(res.getBody().error()).doesNotContain("SQL");
        assertThat(res.getBody().timestamp()).isNotNull();
    }
}
