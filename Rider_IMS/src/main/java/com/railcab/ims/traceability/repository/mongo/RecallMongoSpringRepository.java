package com.railcab.ims.traceability.repository.mongo;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.traceability.persistence.mongo.RecallDocument;

interface RecallMongoSpringRepository extends MongoRepository<RecallDocument, String> {
}
