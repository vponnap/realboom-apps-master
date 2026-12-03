package com.railcab.ims.security.rbac.repository.jpa;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.security.rbac.ElectronicSignature;
import com.railcab.ims.security.rbac.ElectronicSignatureRepository;
import com.railcab.ims.security.rbac.persistence.jpa.ElectronicSignatureEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class ElectronicSignatureJpaRepositoryAdapter implements ElectronicSignatureRepository {

    private final ElectronicSignatureJpaSpringRepository springRepository;

    ElectronicSignatureJpaRepositoryAdapter(ElectronicSignatureJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public ElectronicSignature append(ElectronicSignature signature) {
        return toDomain(springRepository.save(toEntity(signature)));
    }

    private ElectronicSignature toDomain(ElectronicSignatureEntity entity) {
        return ElectronicSignature.builder()
                .id(entity.getId())
                .actorId(entity.getActorId())
                .printedName(entity.getPrintedName())
                .actionMeaning(entity.getActionMeaning())
                .subjectType(entity.getSubjectType())
                .subjectId(entity.getSubjectId())
                .signedAt(entity.getSignedAt())
                .recordHash(entity.getRecordHash())
                .build();
    }

    private ElectronicSignatureEntity toEntity(ElectronicSignature signature) {
        return ElectronicSignatureEntity.builder()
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
