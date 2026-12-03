package com.railcab.reports.util.security;

import java.io.File;
import java.nio.file.Files;
import java.util.*;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.PathItem;
import org.springdoc.core.service.OpenAPIService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.stereotype.Component;
import org.springframework.context.event.EventListener;
import com.fasterxml.jackson.databind.ObjectMapper;
@Component
@ConditionalOnProperty(prefix = "app.startup.privilege-generator", name = "enabled", havingValue = "true", matchIfMissing = false)
public class PrivilegeJsonGenerator {

    private static final String CLIENT_ID = "Reports";
    private final OpenAPIService openAPIService;

    public PrivilegeJsonGenerator(OpenAPIService openAPIService) {
        this.openAPIService = openAPIService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void generatePrivileges() {
        try {
            OpenAPI openAPI = openAPIService.build(Locale.getDefault());
            if (openAPI == null || openAPI.getPaths() == null || openAPI.getPaths().isEmpty()) {
                System.out.println("OpenAPI paths not initialized yet.");
                return;
            }
            Map<String, PathItem> paths = openAPI.getPaths();
            List<Map<String, Object>> privileges = new ArrayList<>();
            int id = 1;
            for (String api : paths.keySet()) {
                // Ignore documentation/infra endpoints
                if (api.contains("swagger") || api.contains("v3") || api.contains("api-docs") || api.contains("actuator")) {
                    continue;
                }
                String modifiedApi = api.replaceAll("(/\\{.*?})+$", "/**");
                String clean = api.replace("/api/", "")
                        .replaceAll("\\{.*?}", "");
                String[] parts = clean.split("/");
                String module = parts.length > 1
                        ? parts[1].toUpperCase()
                        : "UNKNOWN";
                StringBuilder nameBuilder = new StringBuilder(module);
                for (int i = 2; i < parts.length; i++) {
                    if (!parts[i].isBlank()) {
                        nameBuilder.append("_")
                                .append(parts[i].toUpperCase());
                    }
                }
                String finalName = nameBuilder.toString();
                String finalScope = finalName + "_SCOPE";
                LinkedHashMap<String, Object> priv = new LinkedHashMap<>();
                priv.put("privilegeId", id++);
                priv.put("apipath", modifiedApi);
                priv.put("name", finalName);
                priv.put("scope", finalScope);
                priv.put("type", "API");
                priv.put("description", "Allows executing " + finalName + " operation.");
                privileges.add(priv);
            }
            LinkedHashMap<String, Object> output = new LinkedHashMap<>();
            output.put("clientId", CLIENT_ID);
            output.put("privileges", privileges);
            File outputFile = new File("src/main/resources/Privileges-Reports-2.0.json");
            Files.write(
                    outputFile.toPath(),
                    new ObjectMapper()
                            .writerWithDefaultPrettyPrinter()
                            .writeValueAsBytes(output)
            );
            System.out.println("Privileges JSON generated successfully. Count: " + privileges.size());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
