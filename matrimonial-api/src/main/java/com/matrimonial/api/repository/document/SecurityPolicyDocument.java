package com.matrimonial.api.repository.document;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "security_policy")
public class SecurityPolicyDocument {
    @Id
    private String id;

    @Min(5)
    @Max(120)
    private int sessionTimeoutMinutes;

    @Min(30)
    @Max(365)
    private int passwordRotationDays;

    private boolean forcePasswordChangeOnFirstLogin;

    @NotNull
    private Instant updatedAt;

    private String updatedByUserId;
}
