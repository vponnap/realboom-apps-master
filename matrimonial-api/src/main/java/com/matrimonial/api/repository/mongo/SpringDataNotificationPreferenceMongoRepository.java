package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.NotificationPreferenceDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

interface SpringDataNotificationPreferenceMongoRepository extends MongoRepository<NotificationPreferenceDocument, String> {
    Optional<NotificationPreferenceDocument> findByUserId(String userId);
}
