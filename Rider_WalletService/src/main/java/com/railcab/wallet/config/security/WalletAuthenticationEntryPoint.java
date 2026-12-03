package com.railcab.wallet.config.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.wallet.common.CommonResponseObject;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;

import static com.railcab.wallet.config.security.SecurityConstants.UNAUTHENTICATED_CODE;
import static com.railcab.wallet.config.security.SecurityConstants.UNAUTHENTICATED_MESSAGE;

/** Answers a request without a usable credential with 401 and the {@link CommonResponseObject} envelope. */
@Component
public class WalletAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;
    private final Clock clock;

    public WalletAuthenticationEntryPoint(ObjectMapper objectMapper, Clock clock) {
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
            throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(),
                CommonResponseObject.failure(UNAUTHENTICATED_MESSAGE, UNAUTHENTICATED_CODE, clock.instant()));
    }
}
