package com.matrimonial.api.repository.document;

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
@Document(collection = "user_sessions")
public class UserSessionDocument {
    @Id
    private String id;

    @Indexed
    @NotBlank
    private String userId;

    @NotBlank
    private String device;

    @NotBlank
    private String browser;

    @NotBlank
    private String ipAddress;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant lastActiveAt;

    private boolean revoked;

    @Indexed
    private String refreshTokenHash;

    private Instant refreshExpiresAt;
}
