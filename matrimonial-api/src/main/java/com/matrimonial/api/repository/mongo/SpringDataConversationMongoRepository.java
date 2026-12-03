package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.ConversationDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

interface SpringDataConversationMongoRepository extends MongoRepository<ConversationDocument, String> {
    Optional<ConversationDocument> findByProfileAIdAndProfileBId(String profileAId, String profileBId);

    List<ConversationDocument> findByProfileAIdOrProfileBId(String profileAId, String profileBId);
}
