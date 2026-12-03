package com.railcab.uam.securitypolicy.repository.mongo;

import com.railcab.uam.securitypolicy.persistence.mongo.SecurityPolicyDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

interface SecurityPolicyMongoSpringRepository extends MongoRepository<SecurityPolicyDocument, String> {
    Optional<SecurityPolicyDocument> findByTenantIdAndApplicationId(String tenantId, String applicationId);
}
