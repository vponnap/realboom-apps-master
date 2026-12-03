package com.matrimonial.api.exception;

import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.ErrorResponse;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.TransactionSystemException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
    private final GlobalExceptionHandler handler;

    {
        messageSource.setBasenames("i18n/messages");
        messageSource.setDefaultEncoding("UTF-8");
        handler = new GlobalExceptionHandler(messageSource);
    }
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private ConstraintViolationException realConstraintViolations() {
        Profile invalidProfile = Profile.builder().build();
        var violations = validator.validate(invalidProfile);
        return new ConstraintViolationException(violations);
    }

    @Test
    void handleConstraintViolationBuildsPerFieldErrorMap() {
        ResponseEntity<ErrorResponse> response = handler.handleConstraintViolation(realConstraintViolations());

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        ErrorResponse body = response.getBody();
        assertThat(body.getErrorCode()).isEqualTo("VALIDATION_ERROR");
        assertThat(body.getFieldErrors()).isNotEmpty();
        assertThat(body.getFieldErrors()).containsKey("fullName");
        assertThat(body.getFieldErrors().get("fullName")).doesNotContain("Profile", "jakarta.validation");
    }

    @Test
    void handleTransactionSystemExceptionUnwrapsConstraintViolationAsBadRequest() {
        ConstraintViolationException cause = realConstraintViolations();
        TransactionSystemException wrapped = new TransactionSystemException("commit failed", cause);

        ResponseEntity<ErrorResponse> response = handler.handleTransactionSystemException(wrapped);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getErrorCode()).isEqualTo("VALIDATION_ERROR");
        assertThat(response.getBody().getFieldErrors()).containsKey("fullName");
    }

    @Test
    void handleTransactionSystemExceptionFallsBackToGenericErrorForOtherCauses() {
        TransactionSystemException wrapped = new TransactionSystemException("commit failed", new IllegalStateException("db down"));

        ResponseEntity<ErrorResponse> response = handler.handleTransactionSystemException(wrapped);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody().getErrorCode()).isEqualTo("INTERNAL_ERROR");
    }

    @Test
    void anUnreadableBodyIsABadRequestNotAServerError() {
        ResponseEntity<ErrorResponse> response = handler.handleUnreadableBody(
                new org.springframework.http.converter.HttpMessageNotReadableException("Cannot deserialize value of type OfflinePaymentMode",
                        new org.springframework.mock.http.MockHttpInputMessage(new byte[0])));

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody().getErrorCode()).isEqualTo("INVALID_REQUEST_BODY");
    }
}
