package com.railcab.franchise.config.security;

import static com.railcab.franchise.config.security.SecurityConstants.*;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Stateless security with two chains.
 *
 * <p><b>Internal</b> ({@code /api/v1/franchise/internal/**}): service-to-service only, see
 * {@link ServiceAuthenticationFilter}. End-user tokens never reach it, and the gateway refuses to route to it.
 *
 * <p><b>Everything else</b>: health probes and API docs are open (the Prometheus endpoint needs the service credential); every franchise endpoint needs a valid UAM bearer
 * token. There are deliberately no role checks in this service (no {@code @PreAuthorize}, no role names): authorization
 * is privilege-based and enforced at the API gateway from {@code privilege.json}. What the service itself checks is
 * ownership (an owner reaches only their own franchises).
 */
@Configuration
public class SecurityConfig {

    @Bean
    @Order(1)
    public SecurityFilterChain internalServiceFilterChain(HttpSecurity http, JwtService jwtService,
                                                          FranchiseAuthenticationEntryPoint entryPoint,
                                                          @Value("${rider.internal.service-token:}") String serviceToken)
            throws Exception {
        http.securityMatcher(internalMatchers())
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e.authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler((req, res, ex) -> entryPoint.commence(req, res, null)))
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .addFilterBefore(new ServiceAuthenticationFilter(serviceToken, jwtService),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /** The internal API plus the metrics scrape endpoints, which only a service credential may read. */
    private static String[] internalMatchers() {
        String[] all = java.util.Arrays.copyOf(PROMETHEUS_PATTERNS, PROMETHEUS_PATTERNS.length + 1);
        all[all.length - 1] = INTERNAL_PATTERN;
        return all;
    }

    @Bean
    @Order(2)
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwtService, MeterRegistry meterRegistry,
                                                   FranchiseAuthenticationEntryPoint entryPoint) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e.authenticationEntryPoint(entryPoint))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(ACTUATOR_PATTERN, ROOT_ACTUATOR_PATTERN).permitAll()
                        .requestMatchers(DOC_PATTERNS).permitAll()
                        .anyRequest().authenticated());
        http.addFilterBefore(new JwtAuthenticationFilter(jwtService, meterRegistry), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
