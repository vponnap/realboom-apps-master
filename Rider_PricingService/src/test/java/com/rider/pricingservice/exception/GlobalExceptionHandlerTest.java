package com.rider.pricingservice.exception;

import com.rider.pricingservice.dto.ResponseObject;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    private static void assertEnvelope(ResponseEntity<ResponseObject> r, int status, String message) {
        assertThat(r.getStatusCode().value()).isEqualTo(status);
        assertThat(r.getBody().isStatus()).isFalse();
        assertThat(r.getBody().getObject()).isNull();
        assertThat(r.getBody().getErrorMsg()).isEqualTo(message);
    }

    @Test
    void validationErrorsListFieldAndMessage() throws Exception {
        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(new Object(), "req");
        binding.addError(new FieldError("req", "distanceKm", "must not be null"));
        binding.addError(new FieldError("req", "vehicleType", "must not be blank"));
        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(
                new org.springframework.core.MethodParameter(
                        GlobalExceptionHandlerTest.class.getDeclaredMethod("dummy", String.class), 0), binding);

        assertEnvelope(handler.handleValidationException(ex), 400,
                "distanceKm: must not be null, vehicleType: must not be blank");
    }

    @SuppressWarnings("unused")
    private void dummy(String s) {
    }

    @Test
    void malformedBodyIs400WithoutLeakingDetails() {
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException("secret parser detail", (HttpInputMessage) null);

        assertEnvelope(handler.handleMessageNotReadable(ex), 400, "Request body is missing or malformed.");
    }

    @Test
    void domainExceptionsMapToTheirStatus() {
        assertEnvelope(handler.handlePricingException(new PricingException("bad")), 400, "bad");
        assertEnvelope(handler.handleNotFoundException(new NotFoundException("nope")), 404, "nope");
        assertEnvelope(handler.handleForbiddenException(new ForbiddenException("denied")), 403, "denied");
        assertEnvelope(handler.handleIllegalArgumentException(new IllegalArgumentException("arg")), 400, "arg");
    }

    @Test
    void unexpectedErrorsAreGenericAnd500() {
        assertEnvelope(handler.handleGenericException(new RuntimeException("SQL syntax error near x")), 500,
                "An unexpected error occurred. Please try again.");
    }

    @Test
    void anUnknownPathIsA404WithAFixedMessage() {
        ResponseEntity<ResponseObject> r = handler.handleFrameworkRequestError(
                new org.springframework.web.servlet.NoHandlerFoundException("GET", "/api/v1/pricing/rate-cards", new org.springframework.http.HttpHeaders()));

        assertEnvelope(r, 404, FrameworkErrorMessages.NOT_FOUND);
    }

    @Test
    void theWrongMethodOnAKnownPathIsA405() {
        ResponseEntity<ResponseObject> r = handler.handleFrameworkRequestError(
                new org.springframework.web.HttpRequestMethodNotSupportedException("GET", java.util.List.of("POST")));

        assertEnvelope(r, 405, FrameworkErrorMessages.METHOD_NOT_ALLOWED);
    }

    @Test
    void anUnsupportedContentTypeIsA415AndAMissingParameterIsA400() {
        ResponseEntity<ResponseObject> media = handler.handleFrameworkRequestError(new org.springframework.web.HttpMediaTypeNotSupportedException(
                org.springframework.http.MediaType.TEXT_PLAIN, java.util.List.of(org.springframework.http.MediaType.APPLICATION_JSON)));
        ResponseEntity<ResponseObject> missing = handler.handleFrameworkRequestError(
                new org.springframework.web.bind.MissingServletRequestParameterException("cityCode", "String"));

        assertEnvelope(media, 415, FrameworkErrorMessages.UNSUPPORTED_MEDIA_TYPE);
        assertEnvelope(missing, 400, FrameworkErrorMessages.BAD_REQUEST);
    }

    @Test
    void anythingElseStaysAGenericFailureThatLeaksNoClassName() {
        ResponseEntity<ResponseObject> r = handler.handleGenericException(new IllegalStateException("com.rider.pricingservice.Secret failed"));

        assertThat(r.getStatusCode().value()).isEqualTo(500);
        assertThat(r.getBody().getErrorMsg()).doesNotContain("com.rider");
    }
}
