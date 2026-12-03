package com.railcab.ims.traceability.repository.mongo;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.traceability.persistence.mongo.SerialUnitDocument;

interface SerialUnitMongoSpringRepository extends MongoRepository<SerialUnitDocument, String> {
}
