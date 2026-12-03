package com.railcab.ims.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * IMS has no frontend origin allowed by default (see application.properties) -- this exists so
 * the IMS Angular remote (Rider_IMSWeb, dev server on :4202) can call the API cross-origin.
 * Mirrors AdminAPI's app.cors.allowed-origins convention (shared/config/CorsConfig.java) for
 * consistency, wired directly into SecurityConfig's filter chain rather than via WebMvcConfigurer
 * since Spring Security's own CORS handling is what actually lets preflight OPTIONS requests
 * through .anyRequest().authenticated().
 */
@Configuration
public class CorsConfig {

    @Value("${app.cors.allowed-origins:http://localhost:4200,http://localhost:4202}")
    private List<String> allowedOrigins;

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(allowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(false);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
