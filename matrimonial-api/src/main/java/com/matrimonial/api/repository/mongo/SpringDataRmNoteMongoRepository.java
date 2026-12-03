package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.RmNoteDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

interface SpringDataRmNoteMongoRepository extends MongoRepository<RmNoteDocument, String> {
    List<RmNoteDocument> findByProfileIdOrderByCreatedAtDesc(String profileId);
}
