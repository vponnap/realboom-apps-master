package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "users")
public class UserEntity {

    @Id
    private String id;

    @Column(nullable = false, unique = true)
    @NotBlank
    @Email
    private String email;

    @Column(length = 100)
    private String passwordHash;

    private boolean verified;

    @Column(unique = true)
    private String googleId;

    @ElementCollection(fetch = jakarta.persistence.FetchType.EAGER)
    @CollectionTable(name = "user_roles", joinColumns = @jakarta.persistence.JoinColumn(name = "user_id"))
    @Column(name = "role")
    @Enumerated(EnumType.STRING)
    @NotEmpty
    private List<DomainEnums.Role> roles;

    @NotNull
    @Enumerated(EnumType.STRING)
    private DomainEnums.AccountStatus accountStatus;

    private Instant tokensValidAfter;

    private Instant passwordChangedAt;
    private boolean forcePasswordChange;
    private Instant lastLoginAt;
    private Instant lastFailedLoginAt;
    private int failedLoginAttempts;

    private String phoneNumber;
    private boolean phoneVerified;

    /** See User.avatarFileId. */
    private String avatarFileId;

    /** See User.tenantId. */
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    /** See User.franchiseId. */
    @Column(name = "franchise_id", length = 64)
    private String franchiseId;

    /** See User.registrationSource. */
    @Enumerated(EnumType.STRING)
    @Column(name = "registration_source", length = 16)
    private DomainEnums.RegistrationSource registrationSource;

    @NotNull
    @Enumerated(EnumType.STRING)
    private DomainEnums.Language preferredLanguage;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant updatedAt;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
