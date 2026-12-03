package com.railcab.config.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import io.micrometer.core.instrument.MeterRegistry;

/**
 * Stateless security with two chains.
 *
 * <p><b>Internal</b> ({@code /api/v1/config/internal/**}): service-to-service only, see
 * {@link ServiceAuthenticationFilter}. End-user tokens never reach it.
 *
 * <p><b>Everything else</b>: public (mobile) GETs under {@code /api/v1/config/public/**}, actuator and API docs
 * are open; the admin API needs a valid UAM bearer token. There are deliberately no role checks in this
 * service (no {@code @PreAuthorize}, no role names): authorization is privilege-based and enforced at the API
 * gateway from {@code privilege.json}.
 */
@Configuration
public class SecurityConfig {

    @Value("${rider.internal.service-token:}")
    private String serviceToken;

    @Bean
    @Order(1)
    public SecurityFilterChain internalServiceFilterChain(HttpSecurity http, JwtService jwtService,
                                                          ConfigAuthenticationEntryPoint entryPoint) throws Exception {
        http.securityMatcher(TenantConstants.INTERNAL_PATTERN)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e.authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler((req, res, ex) -> entryPoint.commence(req, res, null)))
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .addFilterBefore(new ServiceAuthenticationFilter(serviceToken, jwtService),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwtService, MeterRegistry meterRegistry,
                                                   ConfigAuthenticationEntryPoint entryPoint) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e.authenticationEntryPoint(entryPoint))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(TenantConstants.ACTUATOR_PATTERN, TenantConstants.ROOT_ACTUATOR_PATTERN).permitAll()
                        .requestMatchers(TenantConstants.DOC_PATTERNS).permitAll()
                        .requestMatchers(HttpMethod.GET, TenantConstants.PUBLIC_PATTERN).permitAll()
                        .anyRequest().authenticated());
        http.addFilterBefore(new JwtAuthenticationFilter(jwtService, meterRegistry), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
