package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.SecurityPolicyDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

interface SpringDataSecurityPolicyMongoRepository extends MongoRepository<SecurityPolicyDocument, String> {
}
