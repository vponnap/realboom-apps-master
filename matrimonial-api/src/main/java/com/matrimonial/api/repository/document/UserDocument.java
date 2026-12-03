package com.matrimonial.api.repository.document;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "users")
public class UserDocument {
    @Id
    private String id;

    @Indexed(unique = true)
    @NotBlank
    @Email
    private String email;

    private String passwordHash;
    private boolean verified;

    @Indexed(unique = true, sparse = true)
    private String googleId;


    @NotEmpty
    private List<DomainEnums.Role> roles;

    @NotNull
    private DomainEnums.AccountStatus accountStatus;

    private Instant tokensValidAfter;

    private Instant passwordChangedAt;
    private boolean forcePasswordChange;
    private Instant lastLoginAt;
    private Instant lastFailedLoginAt;
    private int failedLoginAttempts;

    @org.springframework.data.mongodb.core.index.Indexed
    private String phoneNumber;
    private boolean phoneVerified;

    /** See User.avatarFileId. */
    private String avatarFileId;

    /** See User.tenantId. */
    private String tenantId;

    /** See User.franchiseId. */
    @Indexed
    private String franchiseId;

    /** See User.registrationSource. */
    private DomainEnums.RegistrationSource registrationSource;

    @NotNull
    private DomainEnums.Language preferredLanguage;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant updatedAt;
}
