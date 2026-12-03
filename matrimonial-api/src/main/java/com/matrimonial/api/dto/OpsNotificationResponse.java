package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OpsNotificationResponse {
    private String id;
    private DomainEnums.OpsNotificationType type;
    private String message;
    private String relatedEntityId;
    private boolean read;
    private Instant createdAt;
}
