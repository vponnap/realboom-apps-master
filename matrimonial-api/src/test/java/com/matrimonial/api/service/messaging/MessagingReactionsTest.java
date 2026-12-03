package com.matrimonial.api.service.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import com.matrimonial.api.domain.Conversation;
import com.matrimonial.api.domain.Message;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.MessageResponse;
import com.matrimonial.api.exception.ConversationAccessDeniedException;
import com.matrimonial.api.exception.InvalidMessageException;
import com.matrimonial.api.exception.MessageNotFoundException;
import com.matrimonial.api.exception.MessagingNotAllowedException;
import com.matrimonial.api.repository.ConversationRepository;
import com.matrimonial.api.repository.MessageRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.i18n.LocalizationService;
import com.matrimonial.api.service.notification.NotificationService;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.service.profile.ProfileVisibilityService;
import com.matrimonial.api.service.storage.FileStorageService;

/** Emoji reactions on messages: who may react, one reaction per member, what counts as an emoji, and the live push. */
@ExtendWith(MockitoExtension.class)
class MessagingReactionsTest {

    @Mock private ConversationRepository conversationRepository;
    @Mock private MessageRepository messageRepository;
    @Mock private ProfileRepository profileRepository;
    @Mock private ProfileService profileService;
    @Mock private SimpMessagingTemplate simpMessagingTemplate;
    @Mock private NotificationService notificationService;
    @Mock private ProfileVisibilityService profileVisibilityService;
    @Mock private LocalizationService localizationService;
    @Mock private PresenceService presenceService;
    @Mock private FileStorageService fileStorageService;

    private MessagingService service;
    private final Profile alice = Profile.builder().id("profile-1").userId("user-1").fullName("Alice").build();
    private final Profile bob = Profile.builder().id("profile-2").userId("user-2").fullName("Bob").build();
    private final Conversation conversation = Conversation.builder().id("conv-1").profileAId("profile-1").profileBId("profile-2").build();

    @BeforeEach
    void setUp() {
        service = new MessagingService(conversationRepository, messageRepository, profileRepository, profileService, fileStorageService,
                simpMessagingTemplate, notificationService, profileVisibilityService, localizationService, presenceService,
                com.matrimonial.api.service.identity.AllowAllOrganizations.visibility(),
                org.mockito.Mockito.mock(com.matrimonial.api.service.engagement.MatrimonyEngagementPolicyResolver.class, inv -> com.matrimonial.api.service.engagement.EngagementPolicy.selfService(null)));
    }

    private Message message(String senderProfileId) {
        return Message.builder().id("msg-1").conversationId("conv-1").senderProfileId(senderProfileId).content("hello")
                .sentAt(Instant.parse("2026-10-24T10:00:00Z")).build();
    }

    /** Alice (user-1) is the caller; the message exists in her conversation with Bob; they are still matched and not blocked. */
    private void aliceReactsInHerConversation(Message message) {
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(alice);
        when(messageRepository.findById("msg-1")).thenReturn(Optional.of(message));
        when(conversationRepository.findById("conv-1")).thenReturn(Optional.of(conversation));
        when(profileVisibilityService.isMutualMatch("profile-2", "profile-1")).thenReturn(true);
    }

    @Test
    void theRecipientOfAMessageReactsAndTheSenderIsToldLive() {
        Message message = message("profile-2");
        aliceReactsInHerConversation(message);
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(bob));

        MessageResponse response = service.react("user-1", "msg-1", "❤️");

        assertThat(response.getRecipientReaction()).isEqualTo("❤️");
        assertThat(response.getSenderReaction()).isNull();
        verify(simpMessagingTemplate).convertAndSendToUser(eq("user-2"), eq("/queue/messages.reacted"), any(MessageResponse.class));
    }

    @Test
    void theSenderOfAMessageMayReactToItToo() {
        Message message = message("profile-1");
        aliceReactsInHerConversation(message);
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(bob));

        MessageResponse response = service.react("user-1", "msg-1", "😂");

        assertThat(response.getSenderReaction()).isEqualTo("😂");
        assertThat(response.getRecipientReaction()).isNull();
    }

    @Test
    void aNewReactionReplacesTheEarlierOneOfTheSameMember() {
        Message message = message("profile-2");
        message.setRecipientReaction("👍");
        aliceReactsInHerConversation(message);
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(bob));

        assertThat(service.react("user-1", "msg-1", "🙏").getRecipientReaction()).isEqualTo("🙏");
    }

    @Test
    void theOtherMembersReactionIsLeftAlone() {
        Message message = message("profile-2");
        message.setSenderReaction("😮");
        aliceReactsInHerConversation(message);
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(bob));

        MessageResponse response = service.react("user-1", "msg-1", "👍");

        assertThat(response.getSenderReaction()).isEqualTo("😮");
        assertThat(response.getRecipientReaction()).isEqualTo("👍");
    }

    @Test
    void removingTheReactionClearsOnlyTheCallersOwn() {
        Message message = message("profile-2");
        message.setRecipientReaction("👍");
        message.setSenderReaction("😮");
        aliceReactsInHerConversation(message);
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(bob));

        MessageResponse response = service.removeReaction("user-1", "msg-1");

        assertThat(response.getRecipientReaction()).isNull();
        assertThat(response.getSenderReaction()).isEqualTo("😮");
    }

    @Test
    void anythingButOneEmojiIsRefusedAndNothingIsSaved() {
        for (String bad : new String[] {"", "   ", null, "hi", "1", "👍👍", "👍 ok", "a👍", "x".repeat(40)}) {
            assertThatThrownBy(() -> service.react("user-1", "msg-1", bad)).isInstanceOf(InvalidMessageException.class);
        }
        verify(messageRepository, never()).save(any());
    }

    @Test
    void joinedSkinTonedAndFlagEmojiCountAsOne() {
        for (String ok : new String[] {"👍", "👍🏽", "❤️", "👩‍❤️‍👨", "🇮🇳", "🙏"}) {
            assertThat(EmojiReaction.isSingleEmoji(ok)).as(ok).isTrue();
        }
        assertThat(EmojiReaction.require("  🎉  ")).isEqualTo("🎉");
    }

    @Test
    void aMemberOutsideTheConversationCannotReact() {
        Message message = message("profile-2");
        Profile stranger = Profile.builder().id("profile-9").userId("user-9").fullName("Eve").build();
        when(profileService.findOwnProfileOrThrow("user-9")).thenReturn(stranger);
        when(messageRepository.findById("msg-1")).thenReturn(Optional.of(message));
        when(conversationRepository.findById("conv-1")).thenReturn(Optional.of(conversation));

        assertThatThrownBy(() -> service.react("user-9", "msg-1", "👍")).isInstanceOf(ConversationAccessDeniedException.class);
        verify(messageRepository, never()).save(any());
    }

    @Test
    void aMessageThatDoesNotExistIsNotFound() {
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(alice);
        when(messageRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.react("user-1", "missing", "👍")).isInstanceOf(MessageNotFoundException.class);
    }

    @Test
    void membersWhoAreNoLongerMatchedCannotReact() {
        Message message = message("profile-2");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(alice);
        when(messageRepository.findById("msg-1")).thenReturn(Optional.of(message));
        when(conversationRepository.findById("conv-1")).thenReturn(Optional.of(conversation));
        when(profileVisibilityService.isMutualMatch("profile-2", "profile-1")).thenReturn(false);

        assertThatThrownBy(() -> service.react("user-1", "msg-1", "👍")).isInstanceOf(MessagingNotAllowedException.class);
        verify(messageRepository, never()).save(any());
    }

    @Test
    void aBlockedConversationCannotBeReactedIn() {
        Message message = message("profile-2");
        aliceReactsInHerConversation(message);
        when(profileVisibilityService.isBlocked("profile-1", "profile-2")).thenReturn(true);

        assertThatThrownBy(() -> service.react("user-1", "msg-1", "👍")).isInstanceOf(MessagingNotAllowedException.class);
        verify(messageRepository, never()).save(any());
    }

    @Test
    void aDeletedMessageCannotBeReactedTo() {
        Message message = message("profile-2");
        message.setDeletedAt(Instant.parse("2026-10-24T11:00:00Z"));
        aliceReactsInHerConversation(message);

        assertThatThrownBy(() -> service.react("user-1", "msg-1", "👍")).isInstanceOf(InvalidMessageException.class);
        verify(messageRepository, never()).save(any());
    }

    @Test
    void aDeletedMessageShowsNoReactions() {
        Message message = message("profile-2");
        message.setSenderReaction("👍");
        message.setRecipientReaction("❤️");
        message.setDeletedAt(Instant.parse("2026-10-24T11:00:00Z"));
        when(profileService.findOwnProfileOrThrow("user-2")).thenReturn(bob);
        when(messageRepository.findById("msg-1")).thenReturn(Optional.of(message));

        MessageResponse response = service.deleteMessage("user-2", "msg-1");

        assertThat(response.getSenderReaction()).isNull();
        assertThat(response.getRecipientReaction()).isNull();
    }
}
