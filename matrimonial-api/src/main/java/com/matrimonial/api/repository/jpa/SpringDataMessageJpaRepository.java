package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

interface SpringDataMessageJpaRepository extends JpaRepository<MessageEntity, String> {
    List<MessageEntity> findByConversationIdOrderBySentAtAsc(String conversationId);

    long countBySentAtGreaterThanEqualAndSentAtLessThan(Instant from, Instant to);

    Optional<MessageEntity> findByAttachmentFileRef(String attachmentFileRef);

    long countBySenderProfileIdAndSentAtGreaterThanEqualAndSentAtLessThan(String senderProfileId, java.time.Instant from, java.time.Instant to);
}
