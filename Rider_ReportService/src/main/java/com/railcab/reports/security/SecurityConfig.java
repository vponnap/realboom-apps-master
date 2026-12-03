package com.railcab.reports.security;

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.railcab.reports.configuration.security.RateLimitFilter;

import lombok.extern.slf4j.Slf4j;

/**
 * Security chain of the service. Authentication is the gateway's: {@link GatewayAuthFilter} accepts a request only when
 * it carries the gateway secret and a user id. The service-to-service paths ({@code /api/v1/reports/internal/**}) are
 * the exception: {@link InternalServiceAuthFilter} authenticates them with the shared service token instead.
 * Authorization to call an endpoint is the gateway's privilege catalogue
 * (see docs/PRIVILEGES_PROPOSAL.md); the service adds no role-name or {@code @PreAuthorize} rules. Finer, data-dependent
 * rules (which reports a user may see) live in {@code ReportAccessScopeService}.
 */
@Slf4j
@Configuration
@EnableWebSecurity
@EnableConfigurationProperties({ ReportsSecurityProperties.class, InternalAuthProperties.class })
public class SecurityConfig {

    private final GatewayAuthFilter gatewayAuthFilter;
    private final InternalServiceAuthFilter internalServiceAuthFilter;
    private final RateLimitFilter rateLimitFilter;
    private final String allowedOrigins;

    public SecurityConfig(GatewayAuthFilter gatewayAuthFilter, InternalServiceAuthFilter internalServiceAuthFilter,
            RateLimitFilter rateLimitFilter, @Value("${app.cors.allowed-origins}") String allowedOrigins) {
        this.gatewayAuthFilter = gatewayAuthFilter;
        this.internalServiceAuthFilter = internalServiceAuthFilter;
        this.rateLimitFilter = rateLimitFilter;
        this.allowedOrigins = allowedOrigins;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Monitoring probes and the (opt-in) OpenAPI documents carry no gateway identity.
                        .requestMatchers(GatewaySecurityConstants.ACTUATOR_PATH_PREFIX + "/**").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        // Service-to-service only: needs the authority InternalServiceAuthFilter grants for a valid
                        // service token. A gateway-authenticated user never has it.
                        .requestMatchers(GatewaySecurityConstants.INTERNAL_PATH_PATTERN)
                                .hasAuthority(GatewaySecurityConstants.SERVICE_AUTHORITY)
                        // Everything else needs the identity GatewayAuthFilter publishes.
                        .anyRequest().authenticated())
                .addFilterBefore(gatewayAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(internalServiceAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(rateLimitFilter, GatewayAuthFilter.class)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        log.info("Configuring CORS with origins: {}", allowedOrigins);
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(Arrays.stream(allowedOrigins.split(",")).map(String::trim).toList());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
