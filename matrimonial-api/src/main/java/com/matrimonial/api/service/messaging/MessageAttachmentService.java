package com.matrimonial.api.service.messaging;

import com.matrimonial.api.domain.Conversation;
import com.matrimonial.api.domain.Message;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.MessageAttachmentResponse;
import com.matrimonial.api.exception.InvalidMessageAttachmentException;
import com.matrimonial.api.exception.MessagingNotAllowedException;
import com.matrimonial.api.repository.ConversationRepository;
import com.matrimonial.api.repository.MessageRepository;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.service.storage.FileStorageService;
import com.matrimonial.api.service.storage.StoredFile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Set;

/**
 * Upload and retrieval of chat attachments.
 *
 * Two-step by design: the file is uploaded on its own and the returned ref is then carried
 * by an ordinary message. That keeps the existing send path - REST and the STOMP
 * `/app/messages.send` destination alike - a small JSON payload, so realtime delivery never
 * has to move bytes and nothing about text messaging changes.
 */
@Service
@RequiredArgsConstructor
public class MessageAttachmentService {

    /**
     * What may be attached. Deliberately an allowlist: an arbitrary upload that later gets
     * served back to another customer is how a file-sharing feature turns into a delivery
     * mechanism for something else.
     */
    private static final Set<String> ALLOWED_IMAGE_TYPES = Set.of(
            "image/jpeg", "image/png", "image/gif", "image/webp");

    private static final Set<String> ALLOWED_DOCUMENT_TYPES = Set.of(
            "application/pdf",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "text/plain");

    private final ProfileService profileService;
    private final MessageRepository messageRepository;
    private final ConversationRepository conversationRepository;
    private final FileStorageService fileStorageService;
    private final OperationalSettingsService operationalSettingsService;

    public MessageAttachmentResponse upload(String userId, MultipartFile file) {
        Profile sender = profileService.findOwnProfileOrThrow(userId);
        validate(file);

        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new InvalidMessageAttachmentException("Could not read the uploaded file");
        }

        String fileRef = fileStorageService.store(content, file.getContentType(), sender.getId(),
                com.matrimonial.api.service.storage.DmsUploadPurpose.MESSAGE_ATTACHMENT);
        return MessageAttachmentResponse.builder()
                .fileRef(fileRef)
                .contentType(file.getContentType())
                .fileName(sanitizedName(file.getOriginalFilename()))
                .sizeBytes((long) content.length)
                .build();
    }

    /**
     * Serves an attachment to either party of its conversation.
     *
     * Authorisation runs off the message that carries the ref rather than off the stored
     * file's owner: the recipient never owned the bytes but is exactly who needs to read
     * them. A ref no message references cannot be served at all - that closes the window
     * between uploading a file and sending it, where the ref would otherwise be readable by
     * anyone who guessed it.
     */
    public StoredFile retrieve(String userId, String fileRef) {
        Profile viewer = profileService.findOwnProfileOrThrow(userId);
        Message message = messageRepository.findByAttachmentFileRef(fileRef)
                .orElseThrow(MessagingNotAllowedException::new);
        Conversation conversation = conversationRepository.findById(message.getConversationId())
                .orElseThrow(MessagingNotAllowedException::new);

        boolean participant = viewer.getId().equals(conversation.getProfileAId())
                || viewer.getId().equals(conversation.getProfileBId());
        if (!participant) {
            throw new MessagingNotAllowedException();
        }

        return fileStorageService.retrieve(fileRef).orElseThrow(MessagingNotAllowedException::new);
    }

    private void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidMessageAttachmentException("No file was uploaded");
        }

        String contentType = file.getContentType();
        if (contentType == null) {
            throw new InvalidMessageAttachmentException("This file has no recognisable type");
        }

        // Named explicitly rather than lumped in with "unsupported": video is a deliberate
        // gap, not an oversight. MediaDocument stores bytes inline and BSON caps a document
        // at 16MB, so a real clip cannot be stored at all until FileStorageService is backed
        // by GridFS or S3 - see the storage note in matrimonial-api/CLAUDE.md.
        if (contentType.startsWith("video/")) {
            throw new InvalidMessageAttachmentException(
                    "Video attachments are not supported yet. Share a photo or a document instead.");
        }

        if (!ALLOWED_IMAGE_TYPES.contains(contentType) && !ALLOWED_DOCUMENT_TYPES.contains(contentType)) {
            throw new InvalidMessageAttachmentException(
                    "That file type cannot be attached. Send a photo, a PDF or a document.");
        }

        long maxBytes = operationalSettingsService.maxPhotoSizeBytes();
        if (file.getSize() > maxBytes) {
            throw new InvalidMessageAttachmentException(
                    "That file is too large. The limit is %d MB.".formatted(maxBytes / (1024 * 1024)));
        }
    }

    /**
     * Keeps a display name without letting it be a path. The stored bytes are addressed by
     * an opaque ref, so the name is only ever shown - but it is attacker-supplied text that
     * ends up in a filename on someone else's device when they save it.
     */
    private String sanitizedName(String originalName) {
        if (originalName == null || originalName.isBlank()) return "attachment";
        String name = originalName.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        return name.length() > 120 ? name.substring(name.length() - 120) : name;
    }
}
