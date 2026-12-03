package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.ReferralDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

interface SpringDataReferralMongoRepository extends MongoRepository<ReferralDocument, String> {
    List<ReferralDocument> findByReferrerProfileId(String referrerProfileId);

    List<ReferralDocument> findByAgentUserId(String agentUserId);

    List<ReferralDocument> findByReferredUserId(String referredUserId);
}
