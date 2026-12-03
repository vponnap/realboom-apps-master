package com.matrimonial.api.service.identity;

import com.matrimonial.api.domain.User;
import com.matrimonial.api.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserTenantBackfillTest {
    private final UserRepository users = mock(UserRepository.class);
    private final UamProvisioningClient uam = mock(UamProvisioningClient.class);
    private final UserTenantBackfill backfill = new UserTenantBackfill(users, uam);

    private static User user(String id) {
        return User.builder().id(id).build();
    }

    @Test
    void membersGetTheOrganizationUamRecordsForThem() {
        User a = user("a");
        User b = user("b");
        when(users.findWithoutTenant(UserTenantBackfill.BATCH)).thenReturn(List.of(a, b)).thenReturn(List.of());
        when(uam.tenantsOf(any())).thenReturn(Map.of("a", "org-a", "b", "org-b"));

        assertThat(backfill.run()).isEqualTo(2);
        assertThat(a.getTenantId()).isEqualTo("org-a");
        assertThat(b.getTenantId()).isEqualTo("org-b");
        verify(users, times(2)).save(any());
    }

    @Test
    void accountsUamKnowsNoOrganizationForAreLeftAloneAndTheRunStops() {
        when(users.findWithoutTenant(UserTenantBackfill.BATCH)).thenReturn(List.of(user("x")));
        when(uam.tenantsOf(any())).thenReturn(Map.of());

        assertThat(backfill.run()).isZero();
        verify(users, never()).save(any());
        verify(users, times(1)).findWithoutTenant(UserTenantBackfill.BATCH);
    }
}
