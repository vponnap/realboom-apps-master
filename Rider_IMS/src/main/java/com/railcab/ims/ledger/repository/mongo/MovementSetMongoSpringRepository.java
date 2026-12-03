package com.railcab.ims.ledger.repository.mongo;

import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.ledger.persistence.mongo.MovementSetDocument;

interface MovementSetMongoSpringRepository extends MongoRepository<MovementSetDocument, String> {
    Optional<MovementSetDocument> findByIdempotencyKey(String idempotencyKey);

    Optional<MovementSetDocument> findByReversalOfSetId(String reversalOfSetId);
}
