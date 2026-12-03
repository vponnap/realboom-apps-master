package com.railcab.reports.configuration.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.railcab.reports.constants.ReportsConstants;

@Configuration
public class CorsConfig {

    @Value("${app.cors.allowed-origins}")
    private String allowedOrigins;

    @Bean
    public WebMvcConfigurer corsConfigurer() {
        return new WebMvcConfigurer() {
            @Override
            public void addCorsMappings(CorsRegistry registry) {

                registry.addMapping(ReportsConstants.API_PATH_PATTERN)
                        .allowedOrigins(allowedOrigins.split(","))
                        .allowedMethods(ReportsConstants.CORS_ALLOWED_METHODS)
                        .allowedHeaders(ReportsConstants.CORS_ALLOWED_HEADERS)
                        .exposedHeaders(ReportsConstants.HEADER_AUTHORIZATION)
                        .allowCredentials(true)
                        .maxAge(ReportsConstants.CORS_MAX_AGE_SECONDS);
            }
        };
    }
}