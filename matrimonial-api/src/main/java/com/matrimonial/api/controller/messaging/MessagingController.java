package com.matrimonial.api.controller.messaging;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.ConversationResponse;
import com.matrimonial.api.dto.MessageResponse;
import com.matrimonial.api.dto.ReactionRequest;
import com.matrimonial.api.dto.SendMessageRequest;
import com.matrimonial.api.service.messaging.MessagingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import com.matrimonial.api.dto.MessageAttachmentResponse;
import com.matrimonial.api.service.messaging.MessageAttachmentService;
import com.matrimonial.api.service.storage.StoredFile;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MessagingController {

    private final MessagingService messagingService;
    private final MessageAttachmentService messageAttachmentService;

    @PostMapping(ApiPaths.BASE + "/messages")
    public ResponseEntity<MessageResponse> sendMessage(Authentication authentication,
                                                         @Valid @RequestBody SendMessageRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(messagingService.sendMessage(authentication.getName(), request));
    }

    /** Step one of sending an attachment: store the bytes, get a ref back. */
    @PostMapping(value = ApiPaths.BASE + "/messages/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MessageAttachmentResponse> uploadAttachment(Authentication authentication,
                                                                       @RequestParam("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(messageAttachmentService.upload(authentication.getName(), file));
    }

    /** Bytes for an attachment, served to either party of its conversation. */
    @GetMapping(ApiPaths.BASE + "/messages/attachments/{fileRef}")
    public ResponseEntity<byte[]> getAttachment(Authentication authentication, @PathVariable String fileRef) {
        StoredFile stored = messageAttachmentService.retrieve(authentication.getName(), fileRef);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(stored.getContentType()))
                .body(stored.getContent());
    }

    @GetMapping(ApiPaths.BASE + "/conversations")
    public ResponseEntity<Page<ConversationResponse>> listConversations(Authentication authentication,
                                                                           @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(messagingService.listConversationsPage(authentication.getName(), pageable));
    }

    @GetMapping(ApiPaths.BASE + "/conversations/{conversationId}/messages")
    public ResponseEntity<Page<MessageResponse>> listMessages(Authentication authentication,
                                                                @PathVariable String conversationId,
                                                                @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(messagingService.listMessagesPage(authentication.getName(), conversationId, pageable));
    }

    @PostMapping(ApiPaths.BASE + "/conversations/{conversationId}/read")
    public ResponseEntity<Void> markAsRead(Authentication authentication, @PathVariable String conversationId) {
        messagingService.markAsRead(authentication.getName(), conversationId);
        return ResponseEntity.noContent().build();
    }

    /** Sets (or replaces) the caller's emoji reaction on a message of one of their conversations. */
    @PutMapping(ApiPaths.BASE + "/messages/{messageId}/reaction")
    public ResponseEntity<MessageResponse> react(Authentication authentication, @PathVariable String messageId,
                                                  @Valid @RequestBody ReactionRequest request) {
        return ResponseEntity.ok(messagingService.react(authentication.getName(), messageId, request.getEmoji()));
    }

    /** Removes the caller's reaction on a message. */
    @DeleteMapping(ApiPaths.BASE + "/messages/{messageId}/reaction")
    public ResponseEntity<MessageResponse> removeReaction(Authentication authentication, @PathVariable String messageId) {
        return ResponseEntity.ok(messagingService.removeReaction(authentication.getName(), messageId));
    }

    @DeleteMapping(ApiPaths.BASE + "/messages/{messageId}")
    public ResponseEntity<MessageResponse> deleteMessage(Authentication authentication, @PathVariable String messageId) {
        return ResponseEntity.ok(messagingService.deleteMessage(authentication.getName(), messageId));
    }
}
