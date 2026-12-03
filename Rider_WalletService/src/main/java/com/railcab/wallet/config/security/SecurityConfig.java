package com.railcab.wallet.config.security;

import com.railcab.wallet.config.WalletProperties;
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

import static com.railcab.wallet.config.security.SecurityConstants.*;

/**
 * Stateless security with two chains.
 *
 * <p><b>Internal</b> ({@code /api/v1/wallet/internal/**}): service-to-service only (see
 * {@link ServiceAuthenticationFilter}); end-user tokens never authenticate here.
 *
 * <p><b>Everything else</b>: actuator and API docs are open; every other endpoint needs a UAM bearer token. There are
 * no role annotations: which staff may call which admin endpoint is decided by the gateway from
 * {@code privilege.json}. The service itself enforces ownership (customer and agent endpoints use only the token's
 * subject) and the agent role (in the application layer), as the design requires.
 */
@Configuration
public class SecurityConfig {

    @Bean
    @Order(1)
    public SecurityFilterChain internalServiceFilterChain(HttpSecurity http, JwtService jwtService,
                                                          WalletAuthenticationEntryPoint entryPoint,
                                                          WalletProperties properties,
                                                          @Value("${rider.internal.service-token:}") String serviceToken)
            throws Exception {
        http.securityMatcher(INTERNAL_PATTERN)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e.authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler((req, res, ex) -> entryPoint.commence(req, res, null)))
                .authorizeHttpRequests(auth -> auth.anyRequest().hasRole(SERVICE_ROLE))
                .addFilterBefore(new ServiceAuthenticationFilter(serviceToken, jwtService, properties.defaultTenant()),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwtService, MeterRegistry meterRegistry,
                                                   WalletAuthenticationEntryPoint entryPoint,
                                                   WalletProperties properties) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e.authenticationEntryPoint(entryPoint))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(ACTUATOR_PATTERN, ROOT_ACTUATOR_PATTERN).permitAll()
                        .requestMatchers(DOC_PATTERNS).permitAll()
                        .anyRequest().authenticated());
        http.addFilterBefore(new JwtAuthenticationFilter(jwtService, meterRegistry, properties.defaultTenant()),
                UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
