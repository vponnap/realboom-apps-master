package com.matrimonial.api.domain;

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

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class User {
    private String id;

    @NotBlank
    @Email
    private String email;

    private String passwordHash;
    private boolean verified;
    private String googleId;

    @NotEmpty
    private List<DomainEnums.Role> roles;

    @NotNull
    private DomainEnums.AccountStatus accountStatus;

    /**
     * Any JWT issued (per its "iat" claim) before this cutoff is rejected, even if its
     * signature and expiry are still otherwise valid - null means no cutoff. This is how
     * "log out all devices" and account deletion revoke previously-issued stateless JWTs,
     * see JwtAuthenticationFilter.
     */
    private Instant tokensValidAfter;

    /** Set whenever change-password succeeds - surfaced on the account/security screen. */
    private Instant passwordChangedAt;

    /** True for an account that must change an assigned password - cleared the moment change-password succeeds. Surfaced on login, not enforced by JwtAuthenticationFilter. */
    private boolean forcePasswordChange;

    /** Set on every successful login (the password passed). */
    private Instant lastLoginAt;

    /** Set on a wrong password, reset to null on next success. */
    private Instant lastFailedLoginAt;

    /** Resets to 0 on a successful login - see lastFailedLoginAt for what counts as a failure. */
    private int failedLoginAttempts;

    /**
     * Optional, self-service - unlike email this is never required for registration/login.
     * Changing the number resets phoneVerified to false until the new number is re-verified.
     */
    private String phoneNumber;
    private boolean phoneVerified;

    /**
     * FileStorageService ref for this account's own avatar - the picture of the *staff
     * member or member themselves*, distinct from Profile.photoIds which are the matrimonial
     * photos a profile shows to matches. Ops accounts have no Profile at all, so the ops
     * portal's header/profile picture had nowhere to live until this field existed.
     * Null means "no avatar" - render initials.
     */
    private String avatarFileId;

    /**
     * The organization this member belongs to: the tenantId of their UAM session, refreshed every time they are seen. A member
     * only meets, searches and writes to members of their own organization. Null for an account not yet seen with an organization.
     */
    private String tenantId;

    /**
     * The franchise this customer belongs to (the id of a franchise in Rider_UAM): set when a franchise person adds the customer or
     * the customer signs up with a franchise code. Null for everyone else; people of a franchise only see customers of theirs.
     */
    private String franchiseId;

    /** How the account came to exist (self sign-up, agent, Ops). Null on a record written before this was tracked: read as SELF. */
    private DomainEnums.RegistrationSource registrationSource;


    /**
     * Drives locale for async, recipient-triggered content (emails, push notifications) -
     * independent of the Accept-Language header used for synchronous API error/validation
     * messages, since those two are resolved at different times by different people.
     */
    @NotNull
    private DomainEnums.Language preferredLanguage;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant updatedAt;
}
