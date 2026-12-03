package com.matrimonial.api.repository;

import com.matrimonial.api.domain.Message;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface MessageRepository {
    Message save(Message message);

    Optional<Message> findById(String id);

    /** The message carrying this attachment - the only way to know which conversation,
     *  and therefore which two people, a stored file belongs to. */
    Optional<Message> findByAttachmentFileRef(String attachmentFileRef);

    List<Message> findByConversationIdOrderBySentAtAsc(String conversationId);

    long count();

    /** Analytics: messages sent in [from, to) - counted in the database; bodies are never loaded for a chart. */
    long countSentBetween(Instant from, Instant to);

    /** Messages the member sent in [from, to): the plan-usage figure. Deleted messages still count as sent. */
    long countSentByProfileBetween(String senderProfileId, java.time.Instant from, java.time.Instant to);
}
