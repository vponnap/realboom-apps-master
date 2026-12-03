package com.railcab.ims.legalentity.repository.mongo;

import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.legalentity.persistence.mongo.LegalEntityDocument;

interface LegalEntityMongoSpringRepository extends MongoRepository<LegalEntityDocument, String> {
    Optional<LegalEntityDocument> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);
}
