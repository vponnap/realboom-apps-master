package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.ConsentPurpose;
import com.matrimonial.api.repository.document.CustomerConsentDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

interface SpringDataCustomerConsentMongoRepository extends MongoRepository<CustomerConsentDocument, String> {
    List<CustomerConsentDocument> findByCustomerUserId(String customerUserId);

    Optional<CustomerConsentDocument> findByCustomerUserIdAndPurpose(String customerUserId, ConsentPurpose purpose);
}
