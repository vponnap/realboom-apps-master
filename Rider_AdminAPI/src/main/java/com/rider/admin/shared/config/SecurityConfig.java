package com.rider.admin.shared.config;

import com.rider.admin.shared.security.SecurityConstants;
import com.rider.admin.support.HelpdeskConstants;
import com.rider.admin.shared.security.InternalJwtAuthFilter;
import com.rider.admin.shared.security.JwtAuthenticationFilter;
import com.rider.admin.shared.security.RateLimitFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final InternalJwtAuthFilter internalJwtAuthFilter;
    private final RateLimitFilter rateLimitFilter;
    private final CorsConfigurationSource corsConfigurationSource;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(cors -> cors.configurationSource(corsConfigurationSource))
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            // Matchers below now include /api/v1 explicitly: with context-path removed in favor
            // of ApiVersionConfig, these paths are no longer context-path-relative -- the servlet
            // path IS the full path, and Spring Security's matchers must match it in full.
            // /actuator/health is unchanged (actuator isn't a @RestController, so it was never
            // under context-path's /api prefix's controller mapping side either).
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.POST, SecurityConstants.VENDOR_REGISTER_PATH).permitAll()
                .requestMatchers(SecurityConstants.WEBHOOKS_PATTERN).permitAll()
                // Swagger/OpenAPI docs (read through the gateway's central Swagger UI, no user JWT).
                .requestMatchers(SecurityConstants.DOC_PATTERNS).permitAll()
                .requestMatchers(SecurityConstants.ACTUATOR_HEALTH_PATH).permitAll()
                .requestMatchers(HttpMethod.OPTIONS, SecurityConstants.ALL_PATHS_PATTERN).permitAll()
                // Payment endpoints are called by customer/driver apps without admin JWT
                .requestMatchers(SecurityConstants.PAYMENT_PATTERN).permitAll()
                // /api/internal/** is guarded by InternalJwtAuthFilter (shared platform jwt.secret,
                // a different trust domain from this chain's own app.security.jwt-secret) —
                // server-to-server only, called by Rider_WorkflowService's callback listener.
                .requestMatchers(SecurityConstants.INTERNAL_PATTERN).permitAll()
                // Customer and driver help desk: any signed-in UAM user token (customer and driver tokens included);
                // HelpdeskRequesterResolver then refuses callers that are neither, and the gateway checks HELPDESK_TICKET_*.
                .requestMatchers(HelpdeskConstants.HELPDESK_PATTERN).authenticated()
                .anyRequest().authenticated()
            )
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(internalJwtAuthFilter, JwtAuthenticationFilter.class)
            .addFilterBefore(rateLimitFilter, JwtAuthenticationFilter.class);

        return http.build();
    }

}
