package com.railcab.ims.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfigurationSource;

/**
 * ASM-07 / FR-SEC-001: users authenticate through the corporate IdP (OIDC); IMS holds no password
 * material and validates bearer JWTs only (see {@code spring.security.oauth2.resourceserver.jwt.*}
 * in application.properties). {@link ActorContext} reads the caller's identity off the validated
 * token for every write, so movements/audit events always carry a real {@code actor_id} (§4.4, §7.6
 * BR-065).
 *
 * <p>Scope: this wires authentication only. The full permission catalog, role scoping, and
 * segregation-of-duties matrix (§3, §5.14, FR-SEC-003/004) is the SEC module's own phase of work —
 * not part of the ledger-foundation slice built here. Every authenticated caller can invoke every
 * endpoint for now; do not treat that as the target state.
 */
@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, CorsConfigurationSource corsConfigurationSource) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/**", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt -> {
                }));
        return http.build();
    }
}
