package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.repository.document.SubscriptionDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

interface SpringDataSubscriptionMongoRepository extends MongoRepository<SubscriptionDocument, String> {
    List<SubscriptionDocument> findByProfileIdOrderByCreatedAtDesc(String profileId);

    List<SubscriptionDocument> findByStatus(DomainEnums.SubscriptionStatus status);
}
