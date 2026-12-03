package com.railcab.franchise.common;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

/** Converts the {@code requestObject} of the envelope into an endpoint's request type and validates it. */
@Component
public class CommonRequestMapper {

    private final ObjectMapper objectMapper;
    private final Validator validator;

    public CommonRequestMapper(ObjectMapper objectMapper, Validator validator) {
        this.objectMapper = objectMapper;
        this.validator = validator;
    }

    /**
     * @throws IllegalArgumentException when the envelope carries no payload or it does not fit the type
     * @throws RequestValidationException when the payload breaks the type's Bean Validation rules
     */
    public <T> T requireRequestObject(CommonRequestObject request, Class<T> targetType) {
        if (request == null || request.getRequestObject() == null) {
            throw new IllegalArgumentException("requestObject is required");
        }
        T value;
        try {
            value = objectMapper.convertValue(request.getRequestObject(), targetType);
        } catch (IllegalArgumentException e) {
            // Jackson's text names the Java class and lists every known property: say only what the caller needs to fix.
            throw new IllegalArgumentException(RequestObjectErrors.describe(e));
        }
        Set<ConstraintViolation<T>> violations = validator.validate(value);
        if (!violations.isEmpty()) {
            List<FieldValidationError> errors = violations.stream()
                    .map(v -> new FieldValidationError(v.getPropertyPath().toString(), v.getMessage()))
                    .toList();
            throw new RequestValidationException(errors);
        }
        return value;
    }
}
