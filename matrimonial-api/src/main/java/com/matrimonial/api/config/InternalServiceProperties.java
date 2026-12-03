package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.internal")
public class InternalServiceProperties {
    /**
     * Shared secret other Rider services send in {@code X-Rider-Service-Token}. Blank (the default) rejects every
     * internal call, so the API still starts without it.
     */
    private String serviceToken;

    /**
     * Secret that signs the service tokens Rider_WorkflowService sends as {@code Authorization: Bearer} (its own
     * {@code JWT_SECRET}, the same one UAM uses). Blank rejects every such call.
     */
    private String workflowJwtSecret;
}
