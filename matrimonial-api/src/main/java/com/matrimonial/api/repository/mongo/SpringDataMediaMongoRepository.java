package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.MediaDocument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

interface SpringDataMediaMongoRepository extends MongoRepository<MediaDocument, String> {
    List<MediaDocument> findByVerifiedFalse();
    Page<MediaDocument> findByVerifiedFalse(Pageable pageable);

    Page<MediaDocument> findByDmsDocumentIdIsNull(Pageable pageable);
}
