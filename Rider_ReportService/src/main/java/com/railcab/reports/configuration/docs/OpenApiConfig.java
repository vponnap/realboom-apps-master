package com.railcab.reports.configuration.docs;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    private static final String SECURITY_SCHEME_NAME = "bearerAuth";

    @Bean
    public OpenAPI reportsOpenApi(@Value("${info.app.name:rider-report-service}") String appName,
                                  @Value("${info.app.description:Reports API}") String description,
                                  @Value("${info.app.version:v1}") String version) {
        return new OpenAPI()
                .info(new Info()
                        .title(appName + " API")
                        .description(description)
                        .version(version))
                .components(new Components()
                        .addSecuritySchemes(SECURITY_SCHEME_NAME, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME));
    }

    @Bean
    public GroupedOpenApi reportsV1Api() {
        return GroupedOpenApi.builder()
                .group("reports-v1")
                .pathsToMatch("/api/v1/reports/**")
                .build();
    }
}
