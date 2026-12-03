package com.railcab.ims.integration.repository.mongo;

import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.integration.persistence.mongo.DeadLetterMessageDocument;

interface DeadLetterMessageMongoSpringRepository extends MongoRepository<DeadLetterMessageDocument, String> {
    List<DeadLetterMessageDocument> findByResolvedFalse();

    long countByResolvedFalse();
}
