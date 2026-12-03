package com.matrimonial.api.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * A separate filter chain for {@value InternalServiceConstants#INTERNAL_PATH_PATTERN}: only a caller holding the
 * shared service token gets in, and end-user JWTs are not accepted there. {@link SecurityConfig}, which protects
 * every other path, is left untouched.
 */
@Configuration
@RequiredArgsConstructor
public class InternalServiceSecurityConfig {

    private final InternalServiceProperties properties;
    private final RestAuthenticationEntryPoint restAuthenticationEntryPoint;
    private final RestAccessDeniedHandler restAccessDeniedHandler;

    @Bean
    @Order(1)
    public SecurityFilterChain internalServiceFilterChain(HttpSecurity http) throws Exception {
        return http
                .securityMatcher(InternalServiceConstants.INTERNAL_PATH_PATTERN)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(restAuthenticationEntryPoint)
                        .accessDeniedHandler(restAccessDeniedHandler))
                .authorizeHttpRequests(auth -> auth.anyRequest().hasAuthority(InternalServiceConstants.SERVICE_AUTHORITY))
                .addFilterBefore(new InternalServiceAuthenticationFilter(properties.getServiceToken(), properties.getWorkflowJwtSecret()),
                        UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
