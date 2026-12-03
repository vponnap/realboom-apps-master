package com.matrimonial.api.service.messaging;

import com.matrimonial.api.domain.Conversation;
import com.matrimonial.api.domain.Message;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.ConversationResponse;
import com.matrimonial.api.dto.MessageResponse;
import com.matrimonial.api.dto.SendMessageRequest;
import com.matrimonial.api.exception.ConversationAccessDeniedException;
import com.matrimonial.api.exception.ConversationNotFoundException;
import com.matrimonial.api.exception.InvalidMessageException;
import com.matrimonial.api.exception.MessageAccessDeniedException;
import com.matrimonial.api.exception.MessageNotFoundException;
import com.matrimonial.api.exception.MessagingNotAllowedException;
import com.matrimonial.api.repository.ConversationRepository;
import com.matrimonial.api.repository.MessageRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.i18n.LocalizationService;
import com.matrimonial.api.service.notification.NotificationService;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.service.storage.FileStorageService;
import com.matrimonial.api.service.profile.ProfileVisibilityService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MessagingServiceTest {

    @Mock
    private ConversationRepository conversationRepository;

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private ProfileService profileService;

    @Mock
    private SimpMessagingTemplate simpMessagingTemplate;

    @Mock
    private NotificationService notificationService;

    @Mock
    private ProfileVisibilityService profileVisibilityService;

    @Mock
    private LocalizationService localizationService;

    @Mock
    private PresenceService presenceService;

    @Mock
    private FileStorageService fileStorageService;

    private MessagingService messagingService;

    @BeforeEach
    void setUp() {
        messagingService = new MessagingService(conversationRepository, messageRepository, profileRepository,
                profileService, fileStorageService, simpMessagingTemplate, notificationService,
                profileVisibilityService, localizationService, presenceService, com.matrimonial.api.service.identity.AllowAllOrganizations.visibility(),
                org.mockito.Mockito.mock(com.matrimonial.api.service.engagement.MatrimonyEngagementPolicyResolver.class, inv -> com.matrimonial.api.service.engagement.EngagementPolicy.selfService(null)));
    }

    private Profile profile(String id, String userId, String name) {
        return Profile.builder().id(id).userId(userId).fullName(name).build();
    }

    @Test
    void sendMessageRejectsSelfMessage() {
        Profile sender = profile("profile-1", "user-1", "Alice");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);

        SendMessageRequest request = new SendMessageRequest();
        request.setReceiverProfileId("profile-1");
        request.setContent("hi");

        assertThatThrownBy(() -> messagingService.sendMessage("user-1", request))
                .isInstanceOf(InvalidMessageException.class);
    }

    @Test
    void sendMessageRejectsWhenNoAcceptedInterestExists() {
        Profile sender = profile("profile-1", "user-1", "Alice");
        Profile receiver = profile("profile-2", "user-2", "Bob");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(receiver));
        when(profileVisibilityService.isMutualMatch("profile-1", "profile-2")).thenReturn(false);

        SendMessageRequest request = new SendMessageRequest();
        request.setReceiverProfileId("profile-2");
        request.setContent("hi");

        assertThatThrownBy(() -> messagingService.sendMessage("user-1", request))
                .isInstanceOf(MessagingNotAllowedException.class);

        verify(conversationRepository, never()).save(any());
    }

    @Test
    void sendMessageRejectsWhenBlocked() {
        Profile sender = profile("profile-1", "user-1", "Alice");
        Profile receiver = profile("profile-2", "user-2", "Bob");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(receiver));
        when(profileVisibilityService.isBlocked("profile-1", "profile-2")).thenReturn(true);

        SendMessageRequest request = new SendMessageRequest();
        request.setReceiverProfileId("profile-2");
        request.setContent("hi");

        assertThatThrownBy(() -> messagingService.sendMessage("user-1", request))
                .isInstanceOf(MessagingNotAllowedException.class);

        verify(conversationRepository, never()).save(any());
    }

    @Test
    void sendMessageCreatesConversationAndPushesToRecipientWhenAccepted() {
        Profile sender = profile("profile-1", "user-1", "Alice");
        Profile receiver = profile("profile-2", "user-2", "Bob");

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(receiver));
        when(profileVisibilityService.isMutualMatch("profile-1", "profile-2")).thenReturn(true);
        when(conversationRepository.findByProfileAIdAndProfileBId("profile-1", "profile-2")).thenReturn(Optional.empty());
        when(conversationRepository.save(any(Conversation.class))).thenAnswer(inv -> {
            Conversation c = inv.getArgument(0);
            c.setId("conv-1");
            return c;
        });
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> {
            Message m = inv.getArgument(0);
            m.setId("msg-1");
            return m;
        });

        SendMessageRequest request = new SendMessageRequest();
        request.setReceiverProfileId("profile-2");
        request.setContent("Hello Bob");

        MessageResponse response = messagingService.sendMessage("user-1", request);

        assertThat(response.getId()).isEqualTo("msg-1");
        assertThat(response.getConversationId()).isEqualTo("conv-1");
        verify(simpMessagingTemplate).convertAndSendToUser(eq("user-2"), eq("/queue/messages"), eq(response));
        verify(notificationService).sendPush(eq("user-2"), any(), any(), any(), any());
    }

    @Test
    void sendMessageReusesExistingConversation() {
        Profile sender = profile("profile-1", "user-1", "Alice");
        Profile receiver = profile("profile-2", "user-2", "Bob");
        Conversation existing = Conversation.builder().id("conv-existing").profileAId("profile-1").profileBId("profile-2")
                .createdAt(Instant.now()).build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(receiver));
        when(profileVisibilityService.isMutualMatch("profile-1", "profile-2")).thenReturn(true);
        when(conversationRepository.findByProfileAIdAndProfileBId("profile-1", "profile-2")).thenReturn(Optional.of(existing));
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));

        SendMessageRequest request = new SendMessageRequest();
        request.setReceiverProfileId("profile-2");
        request.setContent("Hi again");

        MessageResponse response = messagingService.sendMessage("user-1", request);

        assertThat(response.getConversationId()).isEqualTo("conv-existing");
        verify(conversationRepository, never()).save(any());
    }

    @Test
    void listMessagesRejectsNonParticipant() {
        Profile viewer = profile("profile-3", "user-3", "Eve");
        Conversation conversation = Conversation.builder().id("conv-1").profileAId("profile-1").profileBId("profile-2").build();

        when(profileService.findOwnProfileOrThrow("user-3")).thenReturn(viewer);
        when(conversationRepository.findById("conv-1")).thenReturn(Optional.of(conversation));

        assertThatThrownBy(() -> messagingService.listMessages("user-3", "conv-1", 0, 20))
                .isInstanceOf(ConversationAccessDeniedException.class);
    }

    @Test
    void listMessagesThrowsWhenConversationMissing() {
        Profile viewer = profile("profile-1", "user-1", "Alice");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(conversationRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> messagingService.listMessages("user-1", "missing", 0, 20))
                .isInstanceOf(ConversationNotFoundException.class);
    }

    @Test
    void listConversationsHidesAThreadWithSomeoneWhoHasUnmatched() {
        Profile viewer = profile("profile-1", "user-1", "Alice");
        Conversation conversation = Conversation.builder().id("conv-1").profileAId("profile-1").profileBId("profile-2")
                .createdAt(Instant.now()).build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(conversationRepository.findByProfileAIdOrProfileBId("profile-1", "profile-1")).thenReturn(List.of(conversation));
        when(profileVisibilityService.isMutualMatch("profile-2", "profile-1")).thenReturn(false);

        assertThat(messagingService.listConversations("user-1")).isEmpty();
    }

    @Test
    void listMessagesRefusesToReopenAnUnmatchedThread() {
        Profile viewer = profile("profile-1", "user-1", "Alice");
        Conversation conversation = Conversation.builder().id("conv-1").profileAId("profile-1").profileBId("profile-2").build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(conversationRepository.findById("conv-1")).thenReturn(Optional.of(conversation));
        when(profileVisibilityService.isMutualMatch("profile-2", "profile-1")).thenReturn(false);

        assertThatThrownBy(() -> messagingService.listMessages("user-1", "conv-1", 0, 20))
                .isInstanceOf(MessagingNotAllowedException.class);
    }

    @Test
    void listMessagesPaginatesInMemory() {
        Profile viewer = profile("profile-1", "user-1", "Alice");
        Conversation conversation = Conversation.builder().id("conv-1").profileAId("profile-1").profileBId("profile-2").build();
        List<Message> messages = List.of(
                Message.builder().id("m1").conversationId("conv-1").senderProfileId("profile-1").content("one").sentAt(Instant.now()).build(),
                Message.builder().id("m2").conversationId("conv-1").senderProfileId("profile-2").content("two").sentAt(Instant.now()).build(),
                Message.builder().id("m3").conversationId("conv-1").senderProfileId("profile-1").content("three").sentAt(Instant.now()).build());

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(conversationRepository.findById("conv-1")).thenReturn(Optional.of(conversation));
        when(profileVisibilityService.isMutualMatch("profile-2", "profile-1")).thenReturn(true);
        when(messageRepository.findByConversationIdOrderBySentAtAsc("conv-1")).thenReturn(messages);

        List<MessageResponse> page = messagingService.listMessages("user-1", "conv-1", 0, 2);

        assertThat(page).hasSize(2);
        assertThat(page.get(0).getId()).isEqualTo("m1");
        assertThat(page.get(1).getId()).isEqualTo("m2");
    }

    @Test
    void listMessagesPageStartsAtTheNewestMessages() {
        Profile viewer = profile("profile-1", "user-1", "Alice");
        Conversation conversation = Conversation.builder().id("conv-1").profileAId("profile-1").profileBId("profile-2").build();
        Instant base = Instant.parse("2026-01-01T10:00:00Z");
        List<Message> messages = List.of(
                Message.builder().id("m1").conversationId("conv-1").senderProfileId("profile-1").content("oldest").sentAt(base).build(),
                Message.builder().id("m2").conversationId("conv-1").senderProfileId("profile-2").content("middle").sentAt(base.plusSeconds(60)).build(),
                Message.builder().id("m3").conversationId("conv-1").senderProfileId("profile-1").content("newest").sentAt(base.plusSeconds(120)).build());

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(conversationRepository.findById("conv-1")).thenReturn(Optional.of(conversation));
        when(profileVisibilityService.isMutualMatch("profile-2", "profile-1")).thenReturn(true);
        when(messageRepository.findByConversationIdOrderBySentAtAsc("conv-1")).thenReturn(messages);

        // A chat screen opens on page 0 and pages backwards, so page 0 has to be
        // the newest slice - an ascending page 0 pinned an active thread to its
        // first messages forever and made everything since look unsaved.
        var firstPage = messagingService.listMessagesPage("user-1", "conv-1", org.springframework.data.domain.PageRequest.of(0, 2));
        assertThat(firstPage.getContent()).extracting(MessageResponse::getId).containsExactly("m3", "m2");
        assertThat(firstPage.getTotalElements()).isEqualTo(3);
        assertThat(firstPage.isLast()).isFalse();

        var olderPage = messagingService.listMessagesPage("user-1", "conv-1", org.springframework.data.domain.PageRequest.of(1, 2));
        assertThat(olderPage.getContent()).extracting(MessageResponse::getId).containsExactly("m1");
        assertThat(olderPage.isLast()).isTrue();
    }

    @Test
    void markAsReadOnlyUpdatesOtherPartysUnreadMessages() {
        Profile viewer = profile("profile-2", "user-2", "Bob");
        Conversation conversation = Conversation.builder().id("conv-1").profileAId("profile-1").profileBId("profile-2").build();
        Message fromOther = Message.builder().id("m1").conversationId("conv-1").senderProfileId("profile-1").content("hi").sentAt(Instant.now()).build();
        Message ownMessage = Message.builder().id("m2").conversationId("conv-1").senderProfileId("profile-2").content("hey").sentAt(Instant.now()).build();

        when(profileService.findOwnProfileOrThrow("user-2")).thenReturn(viewer);
        when(conversationRepository.findById("conv-1")).thenReturn(Optional.of(conversation));
        when(messageRepository.findByConversationIdOrderBySentAtAsc("conv-1")).thenReturn(List.of(fromOther, ownMessage));
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));

        messagingService.markAsRead("user-2", "conv-1");

        assertThat(fromOther.getReadAt()).isNotNull();
        assertThat(ownMessage.getReadAt()).isNull();
        verify(messageRepository, times(1)).save(any(Message.class));
    }

    @Test
    void listConversationsBuildsResponseWithOtherPartyAndLastMessage() {
        Profile viewer = profile("profile-1", "user-1", "Alice");
        Profile other = profile("profile-2", "user-2", "Bob");
        Conversation conversation = Conversation.builder().id("conv-1").profileAId("profile-1").profileBId("profile-2")
                .createdAt(Instant.now()).build();
        Message last = Message.builder().id("m1").conversationId("conv-1").senderProfileId("profile-2").content("hello").sentAt(Instant.now()).build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(conversationRepository.findByProfileAIdOrProfileBId("profile-1", "profile-1")).thenReturn(List.of(conversation));
        when(profileVisibilityService.isMutualMatch("profile-2", "profile-1")).thenReturn(true);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(other));
        when(messageRepository.findByConversationIdOrderBySentAtAsc("conv-1")).thenReturn(List.of(last));

        List<ConversationResponse> result = messagingService.listConversations("user-1");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getOtherProfileId()).isEqualTo("profile-2");
        assertThat(result.get(0).getOtherProfileFullName()).isEqualTo("Bob");
        assertThat(result.get(0).getLastMessagePreview()).isEqualTo("hello");
    }

    @Test
    void listConversationsShowsPlaceholderForDeletedLastMessage() {
        Profile viewer = profile("profile-1", "user-1", "Alice");
        Profile other = profile("profile-2", "user-2", "Bob");
        Conversation conversation = Conversation.builder().id("conv-1").profileAId("profile-1").profileBId("profile-2")
                .createdAt(Instant.now()).build();
        Message last = Message.builder().id("m1").conversationId("conv-1").senderProfileId("profile-2").content("hello")
                .sentAt(Instant.now()).deletedAt(Instant.now()).build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(conversationRepository.findByProfileAIdOrProfileBId("profile-1", "profile-1")).thenReturn(List.of(conversation));
        when(profileVisibilityService.isMutualMatch("profile-2", "profile-1")).thenReturn(true);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(other));
        when(messageRepository.findByConversationIdOrderBySentAtAsc("conv-1")).thenReturn(List.of(last));

        List<ConversationResponse> result = messagingService.listConversations("user-1");

        assertThat(result.get(0).getLastMessagePreview()).isEqualTo("Message deleted");
    }

    @Test
    void listConversationsReflectsOtherPartyOnlineStatus() {
        Profile viewer = profile("profile-1", "user-1", "Alice");
        Profile other = profile("profile-2", "user-2", "Bob");
        Conversation conversation = Conversation.builder().id("conv-1").profileAId("profile-1").profileBId("profile-2")
                .createdAt(Instant.now()).build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(conversationRepository.findByProfileAIdOrProfileBId("profile-1", "profile-1")).thenReturn(List.of(conversation));
        when(profileVisibilityService.isMutualMatch("profile-2", "profile-1")).thenReturn(true);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(other));
        when(messageRepository.findByConversationIdOrderBySentAtAsc("conv-1")).thenReturn(List.of());
        when(presenceService.isOnline("user-2")).thenReturn(true);

        List<ConversationResponse> result = messagingService.listConversations("user-1");

        assertThat(result.get(0).isOtherProfileOnline()).isTrue();
    }

    @Test
    void deleteMessageRedactsContentAndBroadcastsToOtherParticipant() {
        Profile sender = profile("profile-1", "user-1", "Alice");
        Profile other = profile("profile-2", "user-2", "Bob");
        Message message = Message.builder().id("msg-1").conversationId("conv-1").senderProfileId("profile-1")
                .content("secret").sentAt(Instant.now()).build();
        Conversation conversation = Conversation.builder().id("conv-1").profileAId("profile-1").profileBId("profile-2").build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);
        when(messageRepository.findById("msg-1")).thenReturn(Optional.of(message));
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));
        when(conversationRepository.findById("conv-1")).thenReturn(Optional.of(conversation));
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(other));

        MessageResponse response = messagingService.deleteMessage("user-1", "msg-1");

        assertThat(response.isDeleted()).isTrue();
        assertThat(response.getContent()).isNull();
        verify(simpMessagingTemplate).convertAndSendToUser(eq("user-2"), eq("/queue/messages.deleted"), any());
    }

    @Test
    void deleteMessageRejectsWhenNotSender() {
        Profile viewer = profile("profile-2", "user-2", "Bob");
        Message message = Message.builder().id("msg-1").conversationId("conv-1").senderProfileId("profile-1")
                .content("secret").sentAt(Instant.now()).build();

        when(profileService.findOwnProfileOrThrow("user-2")).thenReturn(viewer);
        when(messageRepository.findById("msg-1")).thenReturn(Optional.of(message));

        assertThatThrownBy(() -> messagingService.deleteMessage("user-2", "msg-1"))
                .isInstanceOf(MessageAccessDeniedException.class);

        verify(messageRepository, never()).save(any());
    }

    @Test
    void deleteMessageThrowsWhenMessageMissing() {
        Profile viewer = profile("profile-1", "user-1", "Alice");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(messageRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> messagingService.deleteMessage("user-1", "missing"))
                .isInstanceOf(MessageNotFoundException.class);
    }

    @Test
    void deleteMessageIsIdempotentWhenAlreadyDeleted() {
        Profile sender = profile("profile-1", "user-1", "Alice");
        Message message = Message.builder().id("msg-1").conversationId("conv-1").senderProfileId("profile-1")
                .content("secret").sentAt(Instant.now()).deletedAt(Instant.now()).build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(sender);
        when(messageRepository.findById("msg-1")).thenReturn(Optional.of(message));

        MessageResponse response = messagingService.deleteMessage("user-1", "msg-1");

        assertThat(response.isDeleted()).isTrue();
        verify(messageRepository, never()).save(any());
        verify(simpMessagingTemplate, never()).convertAndSendToUser(any(), eq("/queue/messages.deleted"), any());
    }

    @Test
    void notifyTypingPushesToOtherParticipant() {
        Profile viewer = profile("profile-1", "user-1", "Alice");
        Profile other = profile("profile-2", "user-2", "Bob");
        Conversation conversation = Conversation.builder().id("conv-1").profileAId("profile-1").profileBId("profile-2").build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(conversationRepository.findById("conv-1")).thenReturn(Optional.of(conversation));
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(other));

        messagingService.notifyTyping("user-1", "conv-1", true);

        verify(simpMessagingTemplate).convertAndSendToUser(eq("user-2"), eq("/queue/typing"), any());
    }

    @Test
    void notifyTypingRejectsNonParticipant() {
        Profile viewer = profile("profile-3", "user-3", "Eve");
        Conversation conversation = Conversation.builder().id("conv-1").profileAId("profile-1").profileBId("profile-2").build();

        when(profileService.findOwnProfileOrThrow("user-3")).thenReturn(viewer);
        when(conversationRepository.findById("conv-1")).thenReturn(Optional.of(conversation));

        assertThatThrownBy(() -> messagingService.notifyTyping("user-3", "conv-1", true))
                .isInstanceOf(ConversationAccessDeniedException.class);

        verify(simpMessagingTemplate, never()).convertAndSendToUser(any(), eq("/queue/typing"), any());
    }
}
