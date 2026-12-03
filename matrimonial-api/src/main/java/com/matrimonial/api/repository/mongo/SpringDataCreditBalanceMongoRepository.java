package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.repository.document.CreditBalanceDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

interface SpringDataCreditBalanceMongoRepository extends MongoRepository<CreditBalanceDocument, String> {
    Optional<CreditBalanceDocument> findByProfileIdAndCreditType(String profileId, DomainEnums.CreditType creditType);

    List<CreditBalanceDocument> findByProfileId(String profileId);
}
