package com.matrimonial.api.service.identity;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Keeps this API's own user record in step with the UAM account behind a token: created the first time the account is
 * seen, roles refreshed when UAM's roles change. The record holds only matrimony data (status, language, avatar, token
 * cut-off); identity itself stays in UAM.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UamUserMirror {

    private final UserRepository userRepository;
    private final SelfRegistrationSettings selfRegistration;

    /** @return false when the account cannot be recorded (a UAM token without an email for a first-time user) */
    public boolean ensureUser(UamPrincipal principal) {
        return ensureUser(principal, DomainEnums.RegistrationSource.SELF);
    }

    /** @param source how the account came to exist, recorded when the record is created (an existing record keeps its own) */
    public boolean ensureUser(UamPrincipal principal, DomainEnums.RegistrationSource source) {
        List<DomainEnums.Role> roles = principal.roles().stream().map(DomainEnums.Role::valueOf).distinct().collect(Collectors.toList());
        User existing = userRepository.findById(principal.userId()).orElse(null);
        if (existing == null) {
            return create(principal, roles, source);
        }
        boolean rolesChanged = existing.getRoles() == null || existing.getRoles().size() != roles.size()
                || !existing.getRoles().containsAll(roles);
        // The organization of the session the account is seen in; an account moved to another organization follows it.
        boolean tenantChanged = StringUtils.hasText(principal.tenantId()) && !principal.tenantId().equals(existing.getTenantId());
        // A member who paused their account (self-service deactivate) is back as soon as they sign in again.
        boolean reactivated = existing.getAccountStatus() == DomainEnums.AccountStatus.DEACTIVATED;
        if (rolesChanged || reactivated || tenantChanged) {
            existing.setRoles(roles);
            if (tenantChanged) {
                existing.setTenantId(principal.tenantId());
            }
            if (reactivated) {
                existing.setAccountStatus(DomainEnums.AccountStatus.ACTIVE);
            }
            existing.setUpdatedAt(Instant.now());
            userRepository.save(existing);
        }
        return true;
    }

    /**
     * Records a customer an agent has just had created in UAM, so their matrimony profile can be filed before they have
     * signed in for the first time. Nothing changes for a customer already recorded.
     */
    public boolean ensureCustomer(String userId, String email, String tenantId) {
        return ensureUser(new UamPrincipal(userId, List.of(DomainEnums.Role.CUSTOMER.name()), Instant.now(), email, tenantId),
                DomainEnums.RegistrationSource.AGENT);
    }

    private boolean create(UamPrincipal principal, List<DomainEnums.Role> roles, DomainEnums.RegistrationSource source) {
        if (!StringUtils.hasText(principal.email())) {
            log.warn("UAM user {} has no email in the token, so no matrimony user record can be created", principal.userId());
            return false;
        }
        Optional<User> sameEmail = userRepository.findByEmail(principal.email());
        if (sameEmail.isPresent() && !principal.userId().equals(sameEmail.get().getId())) {
            // UAM is the owner of identity, and its account ids change when its data is reset. A record left from an earlier
            // account keeps the email, so a second record would break the unique email: say so clearly instead of failing deep
            // in the database, and never take the other record over silently (it holds that account's profiles).
            log.warn("Rejected the UAM token of user {}: the matrimony record {} already uses the email {} under another id (the UAM "
                    + "account was probably recreated). Rename or remove the old record (see docs/FRANCHISE_SETUP_GUIDE.md, "
                    + "troubleshooting) and sign in again", principal.userId(), sameEmail.get().getId(), principal.email());
            return false;
        }
        Instant now = Instant.now();
        try {
            saveNew(principal, roles, source, now);
        } catch (DataIntegrityViolationException raced) {
            log.warn("Rejected the UAM token of user {}: the matrimony record could not be created ({}); another request may have "
                    + "created it, the next call will find it", principal.userId(), raced.getClass().getSimpleName());
            return false;
        }
        log.info("Created matrimony user record for UAM user {}", principal.userId());
        return true;
    }

    private void saveNew(UamPrincipal principal, List<DomainEnums.Role> roles, DomainEnums.RegistrationSource source, Instant now) {
        userRepository.save(User.builder()
                .id(principal.userId())
                .email(principal.email())
                .roles(roles)
                .verified(true)
                .accountStatus(initialStatus(roles, source))
                .registrationSource(source)
                .preferredLanguage(DomainEnums.Language.EN)
                .tenantId(StringUtils.hasText(principal.tenantId()) ? principal.tenantId() : null)
                .createdAt(now)
                .updatedAt(now)
                .build());
    }

    /** A new customer waits for Ops to confirm their payment before spending anything; staff and agents have nothing to pay for. */
    private DomainEnums.AccountStatus initialStatus(List<DomainEnums.Role> roles, DomainEnums.RegistrationSource source) {
        boolean staffOrAgent = roles.contains(DomainEnums.Role.OPS) || roles.contains(DomainEnums.Role.AGENT);
        // A deployment may let self-registered customers in at once; customers staff add always go through activation.
        boolean selfActive = source == DomainEnums.RegistrationSource.SELF && !selfRegistration.activationRequired();
        return staffOrAgent || selfActive ? DomainEnums.AccountStatus.ACTIVE : DomainEnums.AccountStatus.PENDING_ACTIVATION;
    }
}
