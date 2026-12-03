package com.matrimonial.api.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matrimonial.api.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;

/**
 * Without this, Spring Security's default entry point returns an empty 401 body
 * for any request under /api/** that lacks a valid JWT - bypassing
 * GlobalExceptionHandler entirely, since that only intercepts exceptions during
 * normal MVC dispatch, which security runs before. This keeps the same
 * ErrorResponse envelope for every error the client can receive.
 */
@Component
@RequiredArgsConstructor
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                          AuthenticationException authException) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);

        ErrorResponse body = ErrorResponse.builder()
                .timestamp(Instant.now())
                .status(HttpStatus.UNAUTHORIZED.value())
                .errorCode("UNAUTHENTICATED")
                .message("Authentication is required to access this resource")
                .build();

        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
