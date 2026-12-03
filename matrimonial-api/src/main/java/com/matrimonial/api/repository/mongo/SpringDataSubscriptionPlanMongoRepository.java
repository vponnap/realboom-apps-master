package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.SubscriptionPlanDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

interface SpringDataSubscriptionPlanMongoRepository extends MongoRepository<SubscriptionPlanDocument, String> {
    List<SubscriptionPlanDocument> findByActiveTrue();
}
