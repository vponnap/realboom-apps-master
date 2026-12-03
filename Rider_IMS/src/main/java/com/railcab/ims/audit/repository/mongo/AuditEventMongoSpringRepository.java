package com.railcab.ims.audit.repository.mongo;

import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.audit.persistence.mongo.AuditEventDocument;

interface AuditEventMongoSpringRepository extends MongoRepository<AuditEventDocument, String> {
    List<AuditEventDocument> findBySubjectTypeAndSubjectIdOrderByOccurredAtDesc(String subjectType, String subjectId);
}
