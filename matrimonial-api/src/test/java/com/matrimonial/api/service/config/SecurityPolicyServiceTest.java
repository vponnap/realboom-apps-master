package com.matrimonial.api.service.config;

import com.matrimonial.api.domain.SecurityPolicy;
import com.matrimonial.api.dto.SecurityPolicyRequest;
import com.matrimonial.api.repository.SecurityPolicyRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SecurityPolicyServiceTest {

    @Mock
    private SecurityPolicyRepository securityPolicyRepository;

    private SecurityPolicyService securityPolicyService;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        securityPolicyService = new SecurityPolicyService(securityPolicyRepository);
    }

    @Test
    void getPolicyReturnsDefaultsWhenNoneStoredYet() {
        when(securityPolicyRepository.findById(SecurityPolicyService.SINGLETON_ID)).thenReturn(Optional.empty());

        var response = securityPolicyService.getPolicy();

        assertThat(response.getSessionTimeoutMinutes()).isEqualTo(30);
        assertThat(response.getPasswordRotationDays()).isEqualTo(90);
    }

    @Test
    void currentSessionTimeoutMinutesReturnsStoredValueWithoutPersistingADefault() {
        SecurityPolicy stored = SecurityPolicy.builder().id(SecurityPolicyService.SINGLETON_ID)
                .sessionTimeoutMinutes(45).passwordRotationDays(60).updatedAt(Instant.now()).build();
        when(securityPolicyRepository.findById(SecurityPolicyService.SINGLETON_ID)).thenReturn(Optional.of(stored));

        assertThat(securityPolicyService.currentSessionTimeoutMinutes()).isEqualTo(45);
        verify(securityPolicyRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void currentSessionTimeoutMinutesReturnsDefaultWhenNoneStored() {
        when(securityPolicyRepository.findById(SecurityPolicyService.SINGLETON_ID)).thenReturn(Optional.empty());

        assertThat(securityPolicyService.currentSessionTimeoutMinutes()).isEqualTo(30);
    }

    @Test
    void updatePolicyPersistsNewValuesAndUpdatedBy() {
        when(securityPolicyRepository.findById(SecurityPolicyService.SINGLETON_ID)).thenReturn(Optional.empty());
        when(securityPolicyRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        SecurityPolicyRequest request = new SecurityPolicyRequest();
        request.setSessionTimeoutMinutes(60);
        request.setPasswordRotationDays(120);
        request.setForcePasswordChangeOnFirstLogin(true);

        var response = securityPolicyService.updatePolicy(request, "ops-user-1");

        assertThat(response.getSessionTimeoutMinutes()).isEqualTo(60);
        assertThat(response.getPasswordRotationDays()).isEqualTo(120);
        assertThat(response.isForcePasswordChangeOnFirstLogin()).isTrue();
        assertThat(response.getUpdatedByUserId()).isEqualTo("ops-user-1");

        ArgumentCaptor<SecurityPolicy> captor = ArgumentCaptor.forClass(SecurityPolicy.class);
        verify(securityPolicyRepository).save(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(SecurityPolicyService.SINGLETON_ID);
    }

    @Test
    void isForcePasswordChangeOnFirstLoginEnabledReturnsFalseWhenNoneStored() {
        when(securityPolicyRepository.findById(SecurityPolicyService.SINGLETON_ID)).thenReturn(Optional.empty());

        assertThat(securityPolicyService.isForcePasswordChangeOnFirstLoginEnabled()).isFalse();
    }

    @Test
    void isForcePasswordChangeOnFirstLoginEnabledReturnsStoredValue() {
        SecurityPolicy stored = SecurityPolicy.builder().id(SecurityPolicyService.SINGLETON_ID)
                .forcePasswordChangeOnFirstLogin(true).updatedAt(Instant.now()).build();
        when(securityPolicyRepository.findById(SecurityPolicyService.SINGLETON_ID)).thenReturn(Optional.of(stored));

        assertThat(securityPolicyService.isForcePasswordChangeOnFirstLoginEnabled()).isTrue();
    }
}
