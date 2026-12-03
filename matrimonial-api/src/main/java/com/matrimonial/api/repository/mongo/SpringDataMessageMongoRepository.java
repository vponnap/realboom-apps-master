package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.MessageDocument;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

interface SpringDataMessageMongoRepository extends MongoRepository<MessageDocument, String> {
    List<MessageDocument> findByConversationIdOrderBySentAtAsc(String conversationId);

    /** Raw filter for the same reason as the findCreatedBetween queries - see those. */
    @Query(value = "{ 'sentAt': { $gte: ?0, $lt: ?1 } }", count = true)
    long countSentBetween(Instant from, Instant to);

    Optional<MessageDocument> findByAttachmentFileRef(String attachmentFileRef);

    long countBySenderProfileIdAndSentAtGreaterThanEqualAndSentAtLessThan(String senderProfileId, java.time.Instant from, java.time.Instant to);
}
