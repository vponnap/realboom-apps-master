package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.CreditGrantDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

interface SpringDataCreditGrantMongoRepository extends MongoRepository<CreditGrantDocument, String> {
    Optional<CreditGrantDocument> findByPaymentTransactionId(String paymentTransactionId);
}
