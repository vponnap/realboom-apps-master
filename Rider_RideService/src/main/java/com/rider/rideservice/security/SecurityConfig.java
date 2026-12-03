package com.rider.rideservice.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.rideservice.shared.dto.ResponseObject;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * Minimal JWT bearer-token validation — same jwt.secret scheme as the monolith.
 * This service does not own login/registration; it trusts tokens issued elsewhere
 * (the identity/auth service in the target architecture) and only needs to know
 * who is calling for ownership checks (rider cancelling their own ride, etc).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {
    @org.springframework.beans.factory.annotation.Value("${rider.internal.service-token:}")
    private String serviceToken;

    private final JwtService jwtService;
    private final ObjectMapper objectMapper;

    public SecurityConfig(JwtService jwtService, ObjectMapper objectMapper) {
        this.jwtService = jwtService;
        this.objectMapper = objectMapper;
    }

    /** Permissive CORS for every origin/method — this service sits behind an API gateway in deployment. */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(List.of("*"));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    /**
     * Stateless JWT auth: CSRF disabled (no cookies/session), all requests authenticated by
     * default except the actuator health/info endpoints, the /ws STOMP handshake (auth is
     * enforced inside the CONNECT interceptor instead), and the specific inter-service
     * endpoints called by Dispatch/Payment/CustomerService — see the inline comments on each
     * matcher below for why each one is trusted at the network level rather than via JWT.
     */
    /**
     * Backend-only endpoints (Dispatch assigns a driver, Payment reports the payment result, AdminAPI's
     * internal admin API) are served by their own chain in which ONLY the service credential
     * (X-Rider-Service-Token) can authenticate. The JWT filter is not part of it, so an end-user bearer
     * token can never reach these paths. That is the whole access rule: a request is either
     * authenticated by the service filter or refused, so no role name is checked here.
     */
    @Bean
    @Order(1)
    public SecurityFilterChain serviceOnlyFilterChain(HttpSecurity http) throws Exception {
        return http
                .securityMatcher(SecurityConstants.SERVICE_ONLY_PATTERNS)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) -> {
                            response.setStatus(HttpStatus.UNAUTHORIZED.value());
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            objectMapper.writeValue(response.getWriter(), ResponseObject.builder()
                                    .status(false)
                                    .errorMsg("Service authentication required.")
                                    .build());
                        })
                )
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .addFilterBefore(new ServiceAuthenticationFilter(serviceToken), UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        return http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) -> {
                            response.setStatus(HttpStatus.UNAUTHORIZED.value());
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            objectMapper.writeValue(response.getWriter(), ResponseObject.builder()
                                    .status(false)
                                    .errorMsg("Authentication required. Please login.")
                                    .build());
                        })
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            response.setStatus(HttpStatus.FORBIDDEN.value());
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            objectMapper.writeValue(response.getWriter(), ResponseObject.builder()
                                    .status(false)
                                    .errorMsg("Access denied. You do not have permission for this action.")
                                    .build());
                        })
                )
                .authorizeHttpRequests(auth -> auth
                        // Actuator and /ws are not @RestController-annotated, so ApiVersionConfig's
                        // addPathPrefix doesn't touch them — they stay unprefixed regardless of API version.
                        // Swagger/OpenAPI docs (read through the gateway's central Swagger UI, no user JWT).
                        .requestMatchers(SecurityConstants.DOC_PATTERNS).permitAll()
                        .requestMatchers(SecurityConstants.HEALTH_PATTERNS).permitAll()
                        // WebSocket HTTP handshake — auth handled inside the STOMP CONNECT interceptor
                        .requestMatchers(SecurityConstants.WS_PATTERNS).permitAll()
                        // Raw call-signaling socket — JWT (?token=) and ride participation are
                        // checked inside RideSignalingWebSocketHandler.
                        .requestMatchers(SecurityConstants.WS_SIGNAL_PATTERN).permitAll()
                        // assign-driver, payment-result and /api/v1/internal/** never reach this chain:
                        // see serviceOnlyFilterChain.
                        // GET /rides/active is no longer open: a user token answers for itself, the service token
                        // (Rider_CustomerService's account-deletion guard) names the customer.
                        // Public trip-tracking page read: the share token in X-Share-Token is the credential, checked in
                        // RideShareLinkService. GET only, so no other method on the path is ever open.
                        .requestMatchers(HttpMethod.GET, SecurityConstants.PUBLIC_TRACK_PATH).permitAll()
                        .anyRequest().authenticated()
                )
                .addFilterBefore(new JwtAuthenticationFilter(jwtService),
                        UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new ServiceAuthenticationFilter(serviceToken), UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
