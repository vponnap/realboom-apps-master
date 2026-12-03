package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.OpsNotificationDocument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

interface SpringDataOpsNotificationMongoRepository extends MongoRepository<OpsNotificationDocument, String> {
    List<OpsNotificationDocument> findByRead(boolean read);

    Page<OpsNotificationDocument> findByRead(boolean read, Pageable pageable);

    long countByRead(boolean read);
}
