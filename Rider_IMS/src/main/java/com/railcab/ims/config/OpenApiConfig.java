package com.railcab.ims.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;

/** FR-INT-001: published, versioned OpenAPI docs at /swagger-ui.html + /v3/api-docs. */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI imsOpenApi() {
        return new OpenAPI().info(new Info()
                .title("RailCab Inventory Management System")
                .description("Ledger-foundation slice: item master, locations, and the stock ledger (IMS-FSD-2.0 §2-§7, §9).")
                .version("v1"));
    }
}
