package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.MatrimonySaleDocument;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

interface SpringDataMatrimonySaleMongoRepository extends MongoRepository<MatrimonySaleDocument, String> {
    Optional<MatrimonySaleDocument> findByEventId(String eventId);
}
