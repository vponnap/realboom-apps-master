package com.railcab.train.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Stateless JWT security. Public: read-only train search endpoints (guests can browse, as in the
 * monolith; rate-limited per client), the signed IRCTC web-view endpoints, actuator and API docs.
 * Everything else needs a valid UAM token.
 *
 * <p>There are deliberately no role checks in this service (no {@code @PreAuthorize}, no role names).
 * Authorization is privilege-based and is enforced at the API gateway from {@code privilege.json}: each
 * endpoint is registered there as an API privilege and granted to roles in Rider_UAM. This service only
 * establishes who the caller is ({@link CurrentUser}) and scopes data to that caller.
 *
 * <p>The IRCTC web-view endpoints are public only because IRCTC and the in-app browser cannot send
 * a bearer token. They are protected by a per-booking signed link instead (see the booking feature).
 */
@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthenticationFilter jwtFilter,
                                                   TrainAuthenticationEntryPoint entryPoint) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e.authenticationEntryPoint(entryPoint))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(SecurityConstants.ACTUATOR_PATTERN, SecurityConstants.ROOT_ACTUATOR_PATTERN).permitAll()
                        .requestMatchers(SecurityConstants.DOC_PATTERNS).permitAll()
                        .requestMatchers(SecurityConstants.PUBLIC_PATTERN).permitAll()
                        .requestMatchers(HttpMethod.GET, SecurityConstants.SEARCH_PATTERN).permitAll()
                        .anyRequest().authenticated());
        http.addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
