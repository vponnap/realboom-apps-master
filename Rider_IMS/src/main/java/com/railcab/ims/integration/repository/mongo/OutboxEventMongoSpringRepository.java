package com.railcab.ims.integration.repository.mongo;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.integration.persistence.mongo.OutboxEventDocument;

interface OutboxEventMongoSpringRepository extends MongoRepository<OutboxEventDocument, String> {

    Page<OutboxEventDocument> findByOccurredAtAfterOrderByOccurredAtAsc(Instant since, Pageable pageable);

    long countByOccurredAtAfter(Instant since);

    List<OutboxEventDocument> findAllByOrderByOccurredAtAsc(Pageable pageable);
}
