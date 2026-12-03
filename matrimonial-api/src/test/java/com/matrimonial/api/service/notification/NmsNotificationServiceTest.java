package com.matrimonial.api.service.notification;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.NotificationPreference;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.repository.NotificationPreferenceRepository;
import com.matrimonial.api.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Notifications go to NMS addressed by user id, with the title and message the caller already wrote. */
class NmsNotificationServiceTest {

    private final NmsClient nms = mock(NmsClient.class);
    private final NotificationPreferenceRepository preferences = mock(NotificationPreferenceRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final NmsNotificationService service = new NmsNotificationService(nms, preferences, users);

    private void choose(DomainEnums.NotificationChannel channel) {
        when(preferences.findByUserId("u1")).thenReturn(Optional.of(NotificationPreference.builder().userId("u1")
                .newInterestChannel(channel).interestAcceptedChannel(channel).newMatchChannel(channel).newMessageChannel(channel).build()));
    }

    @Test
    void aMemberWhoChoseEmailIsEmailedAtTheirOwnAddress() {
        choose(DomainEnums.NotificationChannel.EMAIL);
        when(users.findById("u1")).thenReturn(Optional.of(User.builder().id("u1").email("a@x.com").build()));

        service.sendPush("u1", DomainEnums.NotificationType.NEW_INTEREST, "t", "m", null);

        ArgumentCaptor<NmsClient.Message> captor = ArgumentCaptor.forClass(NmsClient.Message.class);
        verify(nms).send(captor.capture());
        assertThat(captor.getValue().channels()).containsExactly("IN_APP", "EMAIL");
        assertThat(captor.getValue().toEmail()).isEqualTo("a@x.com");
    }

    @Test
    void smsGoesOnlyToAVerifiedNumberOtherwiseItFallsBackToPush() {
        choose(DomainEnums.NotificationChannel.SMS);
        when(users.findById("u1")).thenReturn(Optional.of(User.builder().id("u1").phoneNumber("9876543210").phoneVerified(false).build()));

        service.sendPush("u1", DomainEnums.NotificationType.NEW_MESSAGE, "t", "m", null);

        ArgumentCaptor<NmsClient.Message> captor = ArgumentCaptor.forClass(NmsClient.Message.class);
        verify(nms).send(captor.capture());
        assertThat(captor.getValue().channels()).containsExactly("IN_APP", "FCM_PUSH");
        assertThat(captor.getValue().toPhone()).isNull();
    }

    @Test
    void aMemberWhoTurnedAnEventOffIsNotToldAboutIt() {
        choose(DomainEnums.NotificationChannel.NONE);

        service.sendPush("u1", DomainEnums.NotificationType.NEW_MATCH, "t", "m", null);

        verify(nms, never()).send(any());
    }

    @Test
    void aNotificationIsAddressedToTheUserOnInAppAndPush() {
        service.sendPush("u1", DomainEnums.NotificationType.values()[0], "New interest", "Asha sent you an interest", Map.of("profileId", "p1"));

        ArgumentCaptor<NmsClient.Message> captor = ArgumentCaptor.forClass(NmsClient.Message.class);
        verify(nms).send(captor.capture());
        NmsClient.Message message = captor.getValue();
        assertThat(message.event()).isEqualTo("MATRIMONY_NOTIFICATION");
        assertThat(message.userIds()).containsExactly("u1");
        assertThat(message.channels()).containsExactly("IN_APP", "FCM_PUSH");
        assertThat(message.variables()).containsEntry("title", "New interest").containsEntry("message", "Asha sent you an interest");
    }

    @Test
    void theWireFormatCarriesTheOriginAndOnlyTheRecipientsItHas() {
        var envelope = NmsClient.envelope(new NmsClient.Message("MATRIMONY_NOTIFICATION", Map.of("title", "t", "message", "m"),
                List.of("u1"), List.of("IN_APP"), "u1"));

        @SuppressWarnings("unchecked")
        Map<String, Object> request = (Map<String, Object>) envelope.get("requestObject");
        assertThat(envelope.get("messageID")).isNotNull();
        assertThat(request).containsEntry("sourceService", "matrimonial-api").containsEntry("entityId", "u1")
                .containsKey("userIds").doesNotContainKeys("toEmail", "toPhone", "fcmTokens");
    }

    @Test
    void aFailureInsideNmsNeverReachesTheCaller() {
        Mockito.doThrow(new IllegalStateException("boom")).when(nms).send(Mockito.any());

        service.sendPush("u1", DomainEnums.NotificationType.values()[0], "t", "b", null);
    }
}
