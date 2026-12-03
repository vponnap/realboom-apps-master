package com.matrimonial.api.repository.jpa;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "user_sessions")
public class UserSessionEntity {

    @Id
    private String id;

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

    private String refreshTokenHash;

    private Instant refreshExpiresAt;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
