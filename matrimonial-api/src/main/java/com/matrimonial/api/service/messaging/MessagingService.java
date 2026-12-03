package com.matrimonial.api.service.messaging;

import com.matrimonial.api.domain.Conversation;
import com.matrimonial.api.domain.DomainEnums;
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
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.repository.ConversationRepository;
import com.matrimonial.api.repository.MessageRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.i18n.LocalizationService;
import com.matrimonial.api.service.notification.NotificationService;
import com.matrimonial.api.service.storage.FileStorageService;
import com.matrimonial.api.service.storage.StoredFile;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.service.profile.ProfileVisibilityService;
import com.matrimonial.api.util.InMemoryPaginator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Persists messages regardless of which channel (REST or the WebSocket STOMP
 * destination) a send came through, and - after persisting - pushes the message live
 * to the recipient's WebSocket session if they're connected. This keeps delivery
 * consistent: a REST-sent message still reaches a WS-connected recipient in real time.
 */
@Service
@RequiredArgsConstructor
public class MessagingService {

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final ProfileRepository profileRepository;
    private final ProfileService profileService;
    private final FileStorageService fileStorageService;
    private final SimpMessagingTemplate simpMessagingTemplate;
    private final NotificationService notificationService;
    private final ProfileVisibilityService profileVisibilityService;
    private final LocalizationService localizationService;
    private final PresenceService presenceService;
    private final com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;
    private final com.matrimonial.api.service.engagement.MatrimonyEngagementPolicyResolver engagementPolicies;

    public MessageResponse sendMessage(String senderUserId, SendMessageRequest request) {
        Profile sender = profileService.findOwnProfileOrThrow(senderUserId);
        String receiverProfileId = request.getReceiverProfileId();

        if (sender.getId().equals(receiverProfileId)) {
            throw new InvalidMessageException("You cannot message yourself");
        }
        Profile receiver = profileRepository.findById(receiverProfileId).orElseThrow(ProfileNotFoundException::new);
        if (!organizationVisibility.canSee(senderUserId, receiver)) {
            throw new ProfileNotFoundException();
        }
        // Agent-led organization: introductions go through the agents, so customers do not message each other.
        if (engagementPolicies.forPair(senderUserId, receiver.getUserId()).agentLed()) {
            throw new com.matrimonial.api.exception.AgentLedEngagementException();
        }

        if (profileVisibilityService.isBlocked(sender.getId(), receiverProfileId)) {
            throw new MessagingNotAllowedException();
        }
        if (!profileVisibilityService.isMutualMatch(sender.getId(), receiverProfileId)) {
            throw new MessagingNotAllowedException();
        }

        // Text, an attachment, or both - but not neither. Bean validation cannot express a
        // rule spanning two fields, so it lives here.
        boolean hasText = request.getContent() != null && !request.getContent().isBlank();
        boolean hasAttachment = request.getAttachmentFileRef() != null
                && !request.getAttachmentFileRef().isBlank();
        if (!hasText && !hasAttachment) {
            throw new InvalidMessageException("A message needs either text or an attachment");
        }

        if (com.matrimonial.api.util.ContactInfoDetector.containsContactInfo(request.getContent())) {
            throw new com.matrimonial.api.exception.ContactInfoNotAllowedException();
        }

        Conversation conversation = findOrCreateConversation(sender.getId(), receiverProfileId);

        Instant now = Instant.now();
        Message.MessageBuilder builder = Message.builder()
                .conversationId(conversation.getId())
                .senderProfileId(sender.getId())
                .content(hasText ? request.getContent() : null)
                .sentAt(now);

        if (hasAttachment) {
            // Re-read the stored file rather than trusting the client's metadata: size and
            // content type decide how the other side renders it, and neither should be
            // whatever the sender's JSON claimed.
            StoredFile stored = fileStorageService.retrieve(request.getAttachmentFileRef())
                    .orElseThrow(() -> new InvalidMessageException("That attachment is no longer available"));
            builder.attachmentFileRef(request.getAttachmentFileRef())
                    .attachmentContentType(stored.getContentType())
                    .attachmentFileName(request.getAttachmentFileName())
                    .attachmentSizeBytes((long) stored.getContent().length);
        }

        Message message = builder.build();

        Message saved = messageRepository.save(message);
        MessageResponse response = toResponse(saved);
        // Correlation id lives only on the wire, never in the database - it
        // identifies one send attempt, not the message.
        response.setClientMessageId(request.getClientMessageId());

        simpMessagingTemplate.convertAndSendToUser(receiver.getUserId(), "/queue/messages", response);

        // Echo to the sender too. A STOMP SEND has no reply, so this is the only
        // way a socket sender ever learns the real id and timestamp of what they
        // just sent. Harmless for a REST sender, who also gets it as the HTTP
        // response - the client de-duplicates on message id.
        simpMessagingTemplate.convertAndSendToUser(sender.getUserId(), "/queue/messages", response);
        notificationService.sendPush(receiver.getUserId(), DomainEnums.NotificationType.NEW_MESSAGE,
                localizationService.message(receiver.getUserId(), "push.newMessage.title", sender.getFullName()),
                hasText ? truncate(request.getContent()) : attachmentPreview(saved),
                Map.of("conversationId", conversation.getId(), "profileId", sender.getId(), "fullName", sender.getFullName()));
        return response;
    }

    public List<ConversationResponse> listConversations(String userId) {
        Profile viewer = profileService.findOwnProfileOrThrow(userId);

        return conversationRepository.findByProfileAIdOrProfileBId(viewer.getId(), viewer.getId()).stream()
                // An unmatched pair keeps its Conversation row (history is retained for
                // moderation, and a re-match reactivates the same thread) but the thread
                // must stop appearing for BOTH sides the moment either one unmatches -
                // sending was already refused, so leaving it listed only offers a chat
                // that errors the moment it is used. Filtered here rather than in each
                // client so the Flutter app and the web client behave identically.
                .filter(conversation -> profileVisibilityService.isMutualMatch(
                        otherParticipantId(conversation, viewer.getId()), viewer.getId()))
                .map(conversation -> toConversationResponse(conversation, viewer.getId()))
                .toList();
    }

    /** Same underlying fetch as listConversations - bounded by how many people a user has ever matched/messaged. Most-recently-active first; a conversation with no messages yet (lastMessageAt null) sorts last. */
    public Page<ConversationResponse> listConversationsPage(String userId, Pageable pageable) {
        return InMemoryPaginator.paginate(listConversations(userId), pageable,
                java.util.Comparator.comparing(ConversationResponse::getLastMessageAt,
                        java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder())));
    }

    public List<MessageResponse> listMessages(String userId, String conversationId, int page, int size) {
        Profile viewer = profileService.findOwnProfileOrThrow(userId);
        Conversation conversation = findConversationOrThrow(conversationId);
        assertParticipant(conversation, viewer.getId());
        assertStillMatched(conversation, viewer.getId());

        List<Message> all = messageRepository.findByConversationIdOrderBySentAtAsc(conversationId);
        int effectiveSize = size > 0 ? size : 20;
        int fromIndex = Math.min(Math.max(page, 0) * effectiveSize, all.size());
        int toIndex = Math.min(fromIndex + effectiveSize, all.size());

        return all.subList(fromIndex, toIndex).stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Same underlying fetch as listMessages - a conversation's message count is naturally
     * bounded, not worth pushing pagination into the repository layer.
     *
     * <p>Ordered NEWEST first, which is the opposite of listMessages (whose consumer, the
     * data export, wants a transcript read top to bottom). A chat screen opens on the most
     * recent messages and pages backwards into history, so page 0 has to be the newest
     * slice: with an ascending page 0 an active thread showed its first twenty messages
     * forever and everything said since looked lost, which is exactly what "the history is
     * not being saved" looked like from the app. Clients render ascending and sort the page
     * themselves.
     */
    public Page<MessageResponse> listMessagesPage(String userId, String conversationId, Pageable pageable) {
        Profile viewer = profileService.findOwnProfileOrThrow(userId);
        Conversation conversation = findConversationOrThrow(conversationId);
        assertStillMatched(conversation, viewer.getId());
        assertParticipant(conversation, viewer.getId());

        List<MessageResponse> all = messageRepository.findByConversationIdOrderBySentAtAsc(conversationId).stream()
                .map(this::toResponse)
                .toList();
        return InMemoryPaginator.paginate(all, pageable,
                Comparator.comparing(MessageResponse::getSentAt).reversed());
    }

    public void markAsRead(String userId, String conversationId) {
        Profile viewer = profileService.findOwnProfileOrThrow(userId);
        Conversation conversation = findConversationOrThrow(conversationId);
        assertParticipant(conversation, viewer.getId());

        Instant now = Instant.now();
        messageRepository.findByConversationIdOrderBySentAtAsc(conversationId).stream()
                .filter(message -> !message.getSenderProfileId().equals(viewer.getId()) && message.getReadAt() == null)
                .forEach(message -> {
                    message.setReadAt(now);
                    messageRepository.save(message);
                });
    }

    public MessageResponse deleteMessage(String userId, String messageId) {
        Profile viewer = profileService.findOwnProfileOrThrow(userId);
        Message message = messageRepository.findById(messageId).orElseThrow(MessageNotFoundException::new);

        if (!message.getSenderProfileId().equals(viewer.getId())) {
            throw new MessageAccessDeniedException();
        }

        if (message.getDeletedAt() == null) {
            message.setDeletedAt(Instant.now());
            message = messageRepository.save(message);

            Conversation conversation = findConversationOrThrow(message.getConversationId());
            String otherProfileId = conversation.getProfileAId().equals(viewer.getId())
                    ? conversation.getProfileBId()
                    : conversation.getProfileAId();
            Profile other = profileRepository.findById(otherProfileId).orElse(null);
            if (other != null) {
                simpMessagingTemplate.convertAndSendToUser(other.getUserId(), "/queue/messages.deleted",
                        Map.of("conversationId", conversation.getId(), "messageId", message.getId()));
            }
        }

        return toResponse(message);
    }

    /**
     * Sets the caller's emoji reaction on a message (replacing an earlier one) and tells the other member.
     *
     * @throws InvalidMessageException when the text is not exactly one emoji, or the message was deleted
     */
    public MessageResponse react(String userId, String messageId, String emoji) {
        return changeReaction(userId, messageId, EmojiReaction.require(emoji));
    }

    /** Removes the caller's reaction on a message (nothing happens when they had none). */
    public MessageResponse removeReaction(String userId, String messageId) {
        return changeReaction(userId, messageId, null);
    }

    private MessageResponse changeReaction(String userId, String messageId, String reaction) {
        Profile viewer = profileService.findOwnProfileOrThrow(userId);
        Message message = messageRepository.findById(messageId).orElseThrow(MessageNotFoundException::new);
        Conversation conversation = findConversationOrThrow(message.getConversationId());
        assertParticipant(conversation, viewer.getId());
        assertStillMatched(conversation, viewer.getId());
        String otherProfileId = otherParticipantId(conversation, viewer.getId());
        if (profileVisibilityService.isBlocked(viewer.getId(), otherProfileId)) {
            throw new MessagingNotAllowedException();
        }
        if (message.getDeletedAt() != null) {
            throw new InvalidMessageException("You cannot react to a deleted message");
        }

        if (message.getSenderProfileId().equals(viewer.getId())) {
            message.setSenderReaction(reaction);
        } else {
            message.setRecipientReaction(reaction);
        }
        message = messageRepository.save(message);

        MessageResponse response = toResponse(message);
        Profile other = profileRepository.findById(otherProfileId).orElse(null);
        if (other != null) {
            simpMessagingTemplate.convertAndSendToUser(other.getUserId(), "/queue/messages.reacted", response);
        }
        return response;
    }

    public void notifyTyping(String userId, String conversationId, boolean typing) {
        Profile viewer = profileService.findOwnProfileOrThrow(userId);
        Conversation conversation = findConversationOrThrow(conversationId);
        assertParticipant(conversation, viewer.getId());

        String otherProfileId = conversation.getProfileAId().equals(viewer.getId())
                ? conversation.getProfileBId()
                : conversation.getProfileAId();
        Profile other = profileRepository.findById(otherProfileId).orElse(null);
        if (other != null) {
            simpMessagingTemplate.convertAndSendToUser(other.getUserId(), "/queue/typing",
                    Map.of("conversationId", conversationId, "profileId", viewer.getId(), "typing", typing));
        }
    }

    private Conversation findOrCreateConversation(String profileIdA, String profileIdB) {
        String first = profileIdA.compareTo(profileIdB) <= 0 ? profileIdA : profileIdB;
        String second = profileIdA.compareTo(profileIdB) <= 0 ? profileIdB : profileIdA;

        return conversationRepository.findByProfileAIdAndProfileBId(first, second)
                .orElseGet(() -> conversationRepository.save(Conversation.builder()
                        .profileAId(first)
                        .profileBId(second)
                        .createdAt(Instant.now())
                        .build()));
    }

    private Conversation findConversationOrThrow(String conversationId) {
        return conversationRepository.findById(conversationId).orElseThrow(ConversationNotFoundException::new);
    }

    private void assertParticipant(Conversation conversation, String profileId) {
        if (!conversation.getProfileAId().equals(profileId) && !conversation.getProfileBId().equals(profileId)) {
            throw new ConversationAccessDeniedException();
        }
    }

    private String otherParticipantId(Conversation conversation, String viewerProfileId) {
        return conversation.getProfileAId().equals(viewerProfileId)
                ? conversation.getProfileBId()
                : conversation.getProfileAId();
    }

    /**
     * A conversation only ever exists because the two were matched, so "not currently an
     * active match" means someone unmatched. Reading the history back then is refused the
     * same way sending is - otherwise a client holding a conversationId from before the
     * unmatch could still open the thread.
     */
    private void assertStillMatched(Conversation conversation, String viewerProfileId) {
        if (!profileVisibilityService.isMutualMatch(otherParticipantId(conversation, viewerProfileId), viewerProfileId)) {
            throw new MessagingNotAllowedException();
        }
    }

    private ConversationResponse toConversationResponse(Conversation conversation, String viewerProfileId) {
        String otherProfileId = conversation.getProfileAId().equals(viewerProfileId)
                ? conversation.getProfileBId()
                : conversation.getProfileAId();
        Profile other = profileRepository.findById(otherProfileId).orElse(null);

        List<Message> messages = messageRepository.findByConversationIdOrderBySentAtAsc(conversation.getId());
        Message last = messages.isEmpty() ? null : messages.get(messages.size() - 1);

        return ConversationResponse.builder()
                .id(conversation.getId())
                .otherProfileId(otherProfileId)
                .otherProfileFullName(other != null ? other.getFullName() : null)
                .otherProfilePhotoId(primaryPhotoId(other))
                .lastMessagePreview(last == null ? null : last.getDeletedAt() != null ? "Message deleted" : last.getContent())
                .lastMessageAt(last != null ? last.getSentAt() : null)
                .createdAt(conversation.getCreatedAt())
                .otherProfileOnline(other != null && presenceService.isOnline(other.getUserId()))
                .build();
    }

    /** First photo is the primary one - the same convention every other caller uses. */
    private String primaryPhotoId(Profile profile) {
        if (profile == null || profile.getPhotoIds() == null || profile.getPhotoIds().isEmpty()) {
            return null;
        }
        return profile.getPhotoIds().getFirst();
    }

    private String truncate(String content) {
        if (content == null) return "";
        return content.length() > 100 ? content.substring(0, 100) + "..." : content;
    }

    /** What a push says when there is no text to quote. */
    private String attachmentPreview(Message message) {
        String type = message.getAttachmentContentType();
        return type != null && type.startsWith("image/") ? "Sent a photo" : "Sent a file";
    }

    private MessageResponse toResponse(Message message) {
        boolean deleted = message.getDeletedAt() != null;
        return MessageResponse.builder()
                .id(message.getId())
                .conversationId(message.getConversationId())
                .senderProfileId(message.getSenderProfileId())
                .content(deleted ? null : message.getContent())
                // "Delete for everyone" must take the file with it, not just the text.
                .attachmentFileRef(deleted ? null : message.getAttachmentFileRef())
                .attachmentContentType(deleted ? null : message.getAttachmentContentType())
                .attachmentFileName(deleted ? null : message.getAttachmentFileName())
                .attachmentSizeBytes(deleted ? null : message.getAttachmentSizeBytes())
                .sentAt(message.getSentAt())
                .readAt(message.getReadAt())
                .deleted(deleted)
                .senderReaction(deleted ? null : message.getSenderReaction())
                .recipientReaction(deleted ? null : message.getRecipientReaction())
                .build();
    }
}
