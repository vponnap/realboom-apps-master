package com.railcab.ims.security.rbac.repository.mongo;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.security.rbac.ElectronicSignature;
import com.railcab.ims.security.rbac.ElectronicSignatureRepository;
import com.railcab.ims.security.rbac.persistence.mongo.ElectronicSignatureDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class ElectronicSignatureMongoRepositoryAdapter implements ElectronicSignatureRepository {

    private final ElectronicSignatureMongoSpringRepository springRepository;

    ElectronicSignatureMongoRepositoryAdapter(ElectronicSignatureMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public ElectronicSignature append(ElectronicSignature signature) {
        return toDomain(springRepository.save(toDocument(signature)));
    }

    private ElectronicSignature toDomain(ElectronicSignatureDocument doc) {
        return ElectronicSignature.builder()
                .id(doc.getId())
                .actorId(doc.getActorId())
                .printedName(doc.getPrintedName())
                .actionMeaning(doc.getActionMeaning())
                .subjectType(doc.getSubjectType())
                .subjectId(doc.getSubjectId())
                .signedAt(doc.getSignedAt())
                .recordHash(doc.getRecordHash())
                .build();
    }

    private ElectronicSignatureDocument toDocument(ElectronicSignature signature) {
        return ElectronicSignatureDocument.builder()
                .id(signature.getId())
                .actorId(signature.getActorId())
                .printedName(signature.getPrintedName())
                .actionMeaning(signature.getActionMeaning())
                .subjectType(signature.getSubjectType())
                .subjectId(signature.getSubjectId())
                .signedAt(signature.getSignedAt())
                .recordHash(signature.getRecordHash())
                .build();
    }
}
