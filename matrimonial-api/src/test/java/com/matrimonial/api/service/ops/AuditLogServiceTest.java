package com.matrimonial.api.service.ops;

import com.matrimonial.api.domain.AuditLog;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.AuditLogResponse;
import com.matrimonial.api.repository.AuditLogRepository;
import com.matrimonial.api.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditLogServiceTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    @Mock
    private UserRepository userRepository;

    private AuditLogService auditLogService;

    @BeforeEach
    void setUp() {
        auditLogService = new AuditLogService(auditLogRepository, userRepository);
    }

    @Test
    void recordSavesAllFields() {
        auditLogService.record("ops-1", DomainEnums.AuditAction.PROFILE_APPROVED,
                DomainEnums.AuditEntityType.PROFILE, "profile-1", "Looks good");

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        AuditLog saved = captor.getValue();
        assertThat(saved.getActorUserId()).isEqualTo("ops-1");
        assertThat(saved.getAction()).isEqualTo(DomainEnums.AuditAction.PROFILE_APPROVED);
        assertThat(saved.getEntityType()).isEqualTo(DomainEnums.AuditEntityType.PROFILE);
        assertThat(saved.getEntityId()).isEqualTo("profile-1");
        assertThat(saved.getDetails()).isEqualTo("Looks good");
        assertThat(saved.getCreatedAt()).isNotNull();
    }

    @Test
    void listRecentResolvesActorEmail() {
        AuditLog entry = AuditLog.builder().id("audit-1").actorUserId("ops-1")
                .action(DomainEnums.AuditAction.REPORT_ACTIONED).entityType(DomainEnums.AuditEntityType.REPORT)
                .entityId("report-1").details("resolved").createdAt(Instant.now()).build();
        User actor = User.builder().id("ops-1").email("ops@example.com").build();

        when(auditLogRepository.findRecent(0, 20)).thenReturn(List.of(entry));
        when(userRepository.findById("ops-1")).thenReturn(Optional.of(actor));

        List<AuditLogResponse> result = auditLogService.listRecent(PageRequest.of(0, 20)).getContent();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getActorEmail()).isEqualTo("ops@example.com");
        assertThat(result.get(0).getAction()).isEqualTo(DomainEnums.AuditAction.REPORT_ACTIONED);
    }

    @Test
    void listRecentToleratesMissingActor() {
        AuditLog entry = AuditLog.builder().id("audit-1").actorUserId("missing-user")
                .action(DomainEnums.AuditAction.OPS_USER_SUSPENDED).entityType(DomainEnums.AuditEntityType.OPS_USER)
                .entityId("ops-2").createdAt(Instant.now()).build();

        when(auditLogRepository.findRecent(0, 20)).thenReturn(List.of(entry));
        when(userRepository.findById("missing-user")).thenReturn(Optional.empty());

        List<AuditLogResponse> result = auditLogService.listRecent(PageRequest.of(0, 20)).getContent();

        assertThat(result.get(0).getActorEmail()).isNull();
    }
}
