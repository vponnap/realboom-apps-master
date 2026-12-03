package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.MatrimonySaleReversalDocument;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

interface SpringDataMatrimonySaleReversalMongoRepository extends MongoRepository<MatrimonySaleReversalDocument, String> {
    Optional<MatrimonySaleReversalDocument> findByEventId(String eventId);

    java.util.List<MatrimonySaleReversalDocument> findBySaleEventId(String saleEventId);
}
