package com.matrimonial.api.service.ops;

import com.matrimonial.api.domain.AuditLog;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.AuditLogResponse;
import com.matrimonial.api.repository.AuditLogRepository;
import com.matrimonial.api.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

/**
 * A single cross-domain "who did what when" feed over ops actions that each already keep
 * their own domain-specific review trail (ProfileReview, Report.resolutionNotes, SuccessStory
 * review fields) - this doesn't replace those, callers just also record() here.
 */
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;

    public void record(String actorUserId, DomainEnums.AuditAction action, DomainEnums.AuditEntityType entityType,
                        String entityId, String details) {
        auditLogRepository.save(AuditLog.builder()
                .actorUserId(actorUserId)
                .action(action)
                .entityType(entityType)
                .entityId(entityId)
                .details(details)
                .createdAt(Instant.now())
                .build());
    }

    public Page<AuditLogResponse> listRecent(Pageable pageable) {
        List<AuditLogResponse> content = auditLogRepository.findRecent(pageable.getPageNumber(), pageable.getPageSize()).stream()
                .map(this::toResponse)
                .toList();
        return new PageImpl<>(content, pageable, auditLogRepository.count());
    }

    private AuditLogResponse toResponse(AuditLog auditLog) {
        String actorEmail = userRepository.findById(auditLog.getActorUserId())
                .map(User::getEmail)
                .orElse(null);

        return AuditLogResponse.builder()
                .id(auditLog.getId())
                .actorUserId(auditLog.getActorUserId())
                .actorEmail(actorEmail)
                .action(auditLog.getAction())
                .entityType(auditLog.getEntityType())
                .entityId(auditLog.getEntityId())
                .details(auditLog.getDetails())
                .createdAt(auditLog.getCreatedAt())
                .build();
    }
}
