package com.railcab.ims.audit.repository.jpa;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.audit.persistence.jpa.AuditEventEntity;

interface AuditEventJpaSpringRepository extends JpaRepository<AuditEventEntity, String> {
    List<AuditEventEntity> findBySubjectTypeAndSubjectIdOrderByOccurredAtDesc(String subjectType, String subjectId);
}
