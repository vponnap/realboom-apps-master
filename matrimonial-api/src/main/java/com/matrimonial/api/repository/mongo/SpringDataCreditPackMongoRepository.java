package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.CreditPackDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

interface SpringDataCreditPackMongoRepository extends MongoRepository<CreditPackDocument, String> {
    List<CreditPackDocument> findByActiveTrue();
}
