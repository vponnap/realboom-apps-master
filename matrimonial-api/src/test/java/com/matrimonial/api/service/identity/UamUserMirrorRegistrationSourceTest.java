package com.matrimonial.api.service.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.repository.UserRepository;

/** How a customer's account starts: where it came from, and whether it waits for staff to activate it. */
class UamUserMirrorRegistrationSourceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final SelfRegistrationSettings settings = mock(SelfRegistrationSettings.class);
    private UamUserMirror mirror;

    @BeforeEach
    void setUp() {
        mirror = new UamUserMirror(users, settings);
        when(settings.activationRequired()).thenReturn(true);
        when(users.findById(any())).thenReturn(Optional.empty());
    }

    private User saved() {
        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(users).save(captor.capture());
        return captor.getValue();
    }

    private static UamPrincipal customer(String id) {
        return new UamPrincipal(id, List.of("CUSTOMER"), Instant.now(), id + "@x.com", "org-a");
    }

    @Test
    void aCustomerSeenForTheFirstTimeIsSelfRegisteredAndWaitsForActivation() {
        assertThat(mirror.ensureUser(customer("u1"))).isTrue();

        User user = saved();
        assertThat(user.getRegistrationSource()).isEqualTo(DomainEnums.RegistrationSource.SELF);
        assertThat(user.getAccountStatus()).isEqualTo(DomainEnums.AccountStatus.PENDING_ACTIVATION);
        assertThat(user.getTenantId()).isEqualTo("org-a");
    }

    @Test
    void aCustomerAnAgentAddsIsRecordedAsAgentAddedAndStillWaitsEvenIfSelfActivationIsOff() {
        when(settings.activationRequired()).thenReturn(false);

        mirror.ensureCustomer("u2", "u2@x.com", "org-a");

        User user = saved();
        assertThat(user.getRegistrationSource()).isEqualTo(DomainEnums.RegistrationSource.AGENT);
        assertThat(user.getAccountStatus()).isEqualTo(DomainEnums.AccountStatus.PENDING_ACTIVATION);
    }

    @Test
    void whenActivationIsNotRequiredASelfRegisteredCustomerIsActiveAtOnce() {
        when(settings.activationRequired()).thenReturn(false);

        mirror.ensureUser(customer("u3"));

        assertThat(saved().getAccountStatus()).isEqualTo(DomainEnums.AccountStatus.ACTIVE);
    }

    @Test
    void staffAreActiveAndAnExistingRecordKeepsItsOwnSource() {
        mirror.ensureUser(new UamPrincipal("ops", List.of("OPS"), Instant.now(), "ops@x.com", "org-a"));
        assertThat(saved().getAccountStatus()).isEqualTo(DomainEnums.AccountStatus.ACTIVE);

        User existing = User.builder().id("u4").email("u4@x.com").roles(List.of(DomainEnums.Role.CUSTOMER))
                .accountStatus(DomainEnums.AccountStatus.ACTIVE).registrationSource(DomainEnums.RegistrationSource.AGENT)
                .tenantId("org-a").build();
        when(users.findById("u4")).thenReturn(Optional.of(existing));

        mirror.ensureUser(customer("u4"));

        assertThat(existing.getRegistrationSource()).isEqualTo(DomainEnums.RegistrationSource.AGENT);
        verify(users, never()).save(existing);
    }

    @Test
    void aStaleRecordHoldingTheSameEmailUnderAnotherIdIsNeverTakenOverAndNoSecondRecordIsAttempted() {
        User stale = User.builder().id("old-admin-id").email("admin@x.com").roles(List.of(DomainEnums.Role.OPS))
                .accountStatus(DomainEnums.AccountStatus.ACTIVE).build();
        when(users.findByEmail("admin@x.com")).thenReturn(Optional.of(stale));

        boolean recorded = mirror.ensureUser(new UamPrincipal("new-admin-id", List.of("OPS"), Instant.now(), "admin@x.com", "org-a"));

        assertThat(recorded).isFalse();
        verify(users, never()).save(any());
        assertThat(stale.getId()).isEqualTo("old-admin-id");
    }

    @Test
    void aRecordWithTheSameEmailAndTheSameIdIsNotAConflict() {
        User same = User.builder().id("u6").email("u6@x.com").roles(List.of(DomainEnums.Role.CUSTOMER)).build();
        when(users.findByEmail("u6@x.com")).thenReturn(Optional.of(same));

        assertThat(mirror.ensureUser(customer("u6"))).isTrue();
    }

    @Test
    void aDuplicateKeyRaceWhileCreatingIsRefusedWithoutAnException() {
        when(users.save(any())).thenThrow(new org.springframework.dao.DataIntegrityViolationException("duplicate"));

        assertThat(mirror.ensureUser(customer("u7"))).isFalse();
    }

    @Test
    void anAccountWithoutAnEmailCannotBeRecorded() {
        assertThat(mirror.ensureUser(new UamPrincipal("u5", List.of("CUSTOMER"), Instant.now(), null, null))).isFalse();
        verify(users, never()).save(any());
    }
}
