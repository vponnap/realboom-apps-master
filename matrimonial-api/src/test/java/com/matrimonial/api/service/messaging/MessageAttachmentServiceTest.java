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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MessageAttachmentServiceTest {

    @Mock private ProfileService profileService;
    @Mock private MessageRepository messageRepository;
    @Mock private ConversationRepository conversationRepository;
    @Mock private FileStorageService fileStorageService;
    @Mock private OperationalSettingsService operationalSettingsService;

    private MessageAttachmentService service;

    private final Profile sender = Profile.builder().id("profile-a").userId("user-a").build();

    @BeforeEach
    void setUp() {
        service = new MessageAttachmentService(profileService, messageRepository, conversationRepository,
                fileStorageService, operationalSettingsService);
        when(profileService.findOwnProfileOrThrow("user-a")).thenReturn(sender);
        when(operationalSettingsService.maxPhotoSizeBytes()).thenReturn(5L * 1024 * 1024);
        when(fileStorageService.store(any(), anyString(), anyString(), any())).thenReturn("file-1");
    }

    private MockMultipartFile file(String name, String contentType, int sizeBytes) {
        return new MockMultipartFile("file", name, contentType, new byte[sizeBytes]);
    }

    @Test
    void uploadsAnImageAndReturnsItsRef() {
        MessageAttachmentResponse response = service.upload("user-a", file("holiday.jpg", "image/jpeg", 1024));

        assertThat(response.getFileRef()).isEqualTo("file-1");
        assertThat(response.getContentType()).isEqualTo("image/jpeg");
        assertThat(response.getFileName()).isEqualTo("holiday.jpg");
        assertThat(response.getSizeBytes()).isEqualTo(1024L);
    }

    @Test
    void uploadsAPdf() {
        assertThat(service.upload("user-a", file("bio.pdf", "application/pdf", 2048)).getFileRef())
                .isEqualTo("file-1");
    }

    /**
     * Video is a deliberate gap, not an oversight - MediaDocument stores bytes inline and
     * BSON caps a document at 16MB. The message has to say so rather than "unsupported".
     */
    @Test
    void refusesVideoWithAnExplanation() {
        assertThatThrownBy(() -> service.upload("user-a", file("clip.mp4", "video/mp4", 1024)))
                .isInstanceOf(InvalidMessageAttachmentException.class)
                .hasMessageContaining("Video attachments are not supported yet");
        verify(fileStorageService, never()).store(any(), anyString(), anyString(), any());
    }

    /** An allowlist, not a denylist: anything unrecognised is refused. */
    @Test
    void refusesAnExecutable() {
        assertThatThrownBy(() -> service.upload("user-a", file("setup.exe", "application/x-msdownload", 1024)))
                .isInstanceOf(InvalidMessageAttachmentException.class);
        verify(fileStorageService, never()).store(any(), anyString(), anyString(), any());
    }

    @Test
    void refusesAFileOverTheConfiguredLimit() {
        when(operationalSettingsService.maxPhotoSizeBytes()).thenReturn(1024L);

        assertThatThrownBy(() -> service.upload("user-a", file("big.png", "image/png", 4096)))
                .isInstanceOf(InvalidMessageAttachmentException.class)
                .hasMessageContaining("too large");
    }

    /** A name is display text from a stranger; it must not be able to be a path. */
    @Test
    void stripsAnyPathFromTheDisplayName() {
        assertThat(service.upload("user-a", file("../../etc/passwd.pdf", "application/pdf", 16)).getFileName())
                .isEqualTo("passwd.pdf");
        assertThat(service.upload("user-a", file("C:\\Users\\me\\cv.pdf", "application/pdf", 16)).getFileName())
                .isEqualTo("cv.pdf");
    }

    // ── retrieval ─────────────────────────────────────────────────────────

    private void givenAttachmentInConversationBetween(String a, String b) {
        when(messageRepository.findByAttachmentFileRef("file-1")).thenReturn(Optional.of(
                Message.builder().id("m1").conversationId("c1").attachmentFileRef("file-1").build()));
        when(conversationRepository.findById("c1")).thenReturn(Optional.of(
                Conversation.builder().id("c1").profileAId(a).profileBId(b).build()));
        when(fileStorageService.retrieve("file-1")).thenReturn(Optional.of(
                StoredFile.builder().content(new byte[]{1, 2}).contentType("image/jpeg").build()));
    }

    @Test
    void servesTheAttachmentToTheSender() {
        givenAttachmentInConversationBetween("profile-a", "profile-b");

        assertThat(service.retrieve("user-a", "file-1").getContentType()).isEqualTo("image/jpeg");
    }

    /** The recipient never owned the bytes but is exactly who needs to read them. */
    @Test
    void servesTheAttachmentToTheRecipient() {
        Profile recipient = Profile.builder().id("profile-b").userId("user-b").build();
        when(profileService.findOwnProfileOrThrow("user-b")).thenReturn(recipient);
        givenAttachmentInConversationBetween("profile-a", "profile-b");

        assertThat(service.retrieve("user-b", "file-1")).isNotNull();
    }

    @Test
    void refusesSomeoneOutsideTheConversation() {
        Profile stranger = Profile.builder().id("profile-z").userId("user-z").build();
        when(profileService.findOwnProfileOrThrow("user-z")).thenReturn(stranger);
        givenAttachmentInConversationBetween("profile-a", "profile-b");

        assertThatThrownBy(() -> service.retrieve("user-z", "file-1"))
                .isInstanceOf(MessagingNotAllowedException.class);
    }

    /**
     * Closes the window between uploading a file and sending it: until a message references
     * the ref, nobody can read it - not even the uploader.
     */
    @Test
    void refusesARefNoMessageReferences() {
        when(messageRepository.findByAttachmentFileRef("file-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.retrieve("user-a", "file-1"))
                .isInstanceOf(MessagingNotAllowedException.class);
        verify(fileStorageService, never()).retrieve(anyString());
    }
}
