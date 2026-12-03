package com.matrimonial.api.service.ops;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.OpsNotification;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.OpsNotificationResponse;
import com.matrimonial.api.repository.OpsNotificationRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.identity.OrganizationVisibility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.user.SimpUser;
import org.springframework.messaging.simp.user.SimpUserRegistry;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** An ops notification is stored with its organization and pushed, privately, to that organization's connected staff only. */
class OpsNotificationServiceTest {
    private final OpsNotificationRepository repository = mock(OpsNotificationRepository.class);
    private final SimpMessagingTemplate messaging = mock(SimpMessagingTemplate.class);
    private final OrganizationVisibility visibility = mock(OrganizationVisibility.class);
    private final SimpUserRegistry registry = mock(SimpUserRegistry.class);
    private final UserRepository users = mock(UserRepository.class);
    private final OpsNotificationService service = new OpsNotificationService(repository, messaging, visibility, registry, users);

    private static SimpUser connected(String name) {
        SimpUser user = mock(SimpUser.class);
        when(user.getName()).thenReturn(name);
        return user;
    }

    private void account(String id, String tenant, DomainEnums.Role role) {
        when(visibility.tenantOf(id)).thenReturn(tenant);
        when(users.findById(id)).thenReturn(Optional.of(User.builder().id(id).tenantId(tenant).roles(List.of(role)).build()));
    }

    @BeforeEach
    void saves() {
        when(repository.save(any())).thenAnswer(inv -> {
            OpsNotification n = inv.getArgument(0);
            n.setId("notif-1");
            return n;
        });
    }

    @Test
    void itIsStoredWithTheCallersOrganizationAndPushedOnlyToThatOrganizationsStaff() {
        when(visibility.restrictedTenant()).thenReturn(Optional.of("org-a"));
        account("staff-a", "org-a", DomainEnums.Role.OPS);
        account("staff-b", "org-b", DomainEnums.Role.OPS);
        account("member-a", "org-a", DomainEnums.Role.CUSTOMER);
        Set<SimpUser> online = Set.of(connected("staff-a"), connected("staff-b"), connected("member-a"));
        when(registry.getUsers()).thenReturn(online);

        service.notify(DomainEnums.OpsNotificationType.PROFILE_PENDING_REVIEW, "Priya's profile is awaiting review", "profile-1");

        ArgumentCaptor<OpsNotification> stored = ArgumentCaptor.forClass(OpsNotification.class);
        verify(repository).save(stored.capture());
        assertThat(stored.getValue().getTenantId()).isEqualTo("org-a");
        ArgumentCaptor<OpsNotificationResponse> payload = ArgumentCaptor.forClass(OpsNotificationResponse.class);
        verify(messaging).convertAndSendToUser(eq("staff-a"), eq("/queue/ops-notifications"), payload.capture());
        assertThat(payload.getValue().getRelatedEntityId()).isEqualTo("profile-1");
        verify(messaging, never()).convertAndSendToUser(eq("staff-b"), any(), any());
        verify(messaging, never()).convertAndSendToUser(eq("member-a"), any(), any());
        verify(messaging, never()).convertAndSend(eq("/topic/ops-notifications"), any(Object.class));
    }

    @Test
    void listAndUnreadCountShowOnlyTheCallersOrganization() {
        when(visibility.callerCanSeeTenant("org-a")).thenReturn(true);
        when(visibility.callerCanSeeTenant("org-b")).thenReturn(false);
        when(repository.findByRead(false)).thenReturn(List.of(
                OpsNotification.builder().id("1").tenantId("org-a").build(),
                OpsNotification.builder().id("2").tenantId("org-b").build()));

        assertThat(service.unreadCount()).isEqualTo(1);
    }
}
