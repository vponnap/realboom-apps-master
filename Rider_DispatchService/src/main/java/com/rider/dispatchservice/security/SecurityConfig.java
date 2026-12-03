package com.rider.dispatchservice.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.dispatchservice.shared.dto.ResponseObject;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /** Shared service-to-service secret (header X-Rider-Service-Token) — see ServiceAuthenticationFilter. */
    @org.springframework.beans.factory.annotation.Value("${rider.internal.service-token:}")
    private String serviceToken;

    private final JwtService jwtService;
    private final ObjectMapper objectMapper;
    private final CorsConfigurationSource corsConfigurationSource;

    public SecurityConfig(JwtService jwtService, ObjectMapper objectMapper,
                           CorsConfigurationSource corsConfigurationSource) {
        this.jwtService = jwtService;
        this.objectMapper = objectMapper;
        this.corsConfigurationSource = corsConfigurationSource;
    }

    /**
     * /api/v1/internal/** is served by its own chain in which ONLY the service credential
     * (X-Rider-Service-Token) can authenticate: the JWT filter is not part of it, so an end-user
     * bearer token can never reach these endpoints. That is the whole access rule, so there is no
     * role name to check: a request is either authenticated by the service filter or refused.
     */
    @Bean
    @Order(1)
    public SecurityFilterChain internalServiceFilterChain(HttpSecurity http) throws Exception {
        return http
                .securityMatcher(SecurityConstants.INTERNAL_API_PATTERN)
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
                .addFilterBefore(new ServiceAuthenticationFilter(serviceToken),
                        UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        return http
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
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
                        // Actuator is not @RestController-annotated, so ApiVersionConfig's addPathPrefix
                        // doesn't touch it — it stays unprefixed regardless of API version.
                        // Swagger/OpenAPI docs (read through the gateway's central Swagger UI, no user JWT).
                        .requestMatchers("/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**", "/javadoc", "/javadoc/**").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                        // /api/v1/internal/** never reaches this chain: see internalServiceFilterChain.
                        // Internal service-to-service endpoints (Ride/Location services calling in) —
                        // no end-user JWT to check; secure at the network layer for now.
                        .requestMatchers(SecurityConstants.DISPATCH_API_PATTERN).permitAll()
                        .requestMatchers(SecurityConstants.DISPATCH_DRIVERS_API_PATTERN).permitAll()
                        .anyRequest().authenticated()
                )
                .addFilterBefore(new JwtAuthenticationFilter(jwtService),
                        UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
