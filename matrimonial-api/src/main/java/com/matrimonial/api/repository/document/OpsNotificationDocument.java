package com.matrimonial.api.repository.document;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "ops_notifications")
public class OpsNotificationDocument {
    @Id
    private String id;

    @NotNull
    private DomainEnums.OpsNotificationType type;

    @NotBlank
    private String message;

    @NotBlank
    private String relatedEntityId;

    @Indexed
    private boolean read;

    /** See OpsNotification.tenantId. */
    private String tenantId;

    @NotNull
    private Instant createdAt;
}
