package com.matrimonial.api.repository.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Set;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/**
 * Hibernate runs bean validation on the entity before every insert. A plain text message has no attachment and a photo sent
 * without a caption has no text, so neither field may be required on the stored message (the send API already insists on at
 * least one of the two).
 */
class MessageEntityValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    private static MessageEntity message(String content, String attachmentFileRef) {
        return MessageEntity.builder()
                .conversationId("c1")
                .senderProfileId("p1")
                .content(content)
                .attachmentFileRef(attachmentFileRef)
                .sentAt(Instant.parse("2026-10-24T10:00:00Z"))
                .build();
    }

    @Test
    void aTextMessageWithoutAnAttachmentIsValid() {
        Set<ConstraintViolation<MessageEntity>> problems = validator.validate(message("HI", null));

        assertThat(problems).isEmpty();
    }

    @Test
    void anAttachmentOnlyMessageWithoutTextIsValid() {
        Set<ConstraintViolation<MessageEntity>> problems = validator.validate(message(null, "file-ref-1"));

        assertThat(problems).isEmpty();
    }

    @Test
    void aMessageStillNeedsItsConversationAndSender() {
        MessageEntity broken = MessageEntity.builder().content("HI").build();

        assertThat(validator.validate(broken)).extracting(v -> v.getPropertyPath().toString())
                .containsExactlyInAnyOrder("conversationId", "senderProfileId");
    }

    @Test
    void textLongerThanTheLimitIsRefused() {
        assertThat(validator.validate(message("x".repeat(2001), null))).extracting(v -> v.getPropertyPath().toString())
                .containsExactly("content");
    }
}
