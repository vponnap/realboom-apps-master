package com.matrimonial.api.service.ops;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.Report;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.ReportDecisionRequest;
import com.matrimonial.api.dto.ReportResponse;
import com.matrimonial.api.exception.InvalidReportDecisionException;
import com.matrimonial.api.exception.ReportNotFoundException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.ReportRepository;
import com.matrimonial.api.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportReviewServiceTest {

    @Mock
    private ReportRepository reportRepository;

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private UserRepository userRepository;


    @Mock
    private AuditLogService auditLogService;

    private ReportReviewService reportReviewService;

    @BeforeEach
    void setUp() {
        reportReviewService = new ReportReviewService(reportRepository, profileRepository, userRepository, auditLogService, com.matrimonial.api.service.identity.AllowAllOrganizations.visibility());
    }

    private Report pendingReport() {
        return Report.builder().id("report-1").reporterProfileId("profile-1").reportedProfileId("profile-2")
                .reason(DomainEnums.ReportReason.HARASSMENT).notes("original complaint")
                .status(DomainEnums.ReportStatus.PENDING).createdAt(Instant.now()).build();
    }

    @Test
    void reviewQueueDefaultsToPending() {
        Pageable pageable = PageRequest.of(0, 20);
        when(reportRepository.findByStatus(DomainEnums.ReportStatus.PENDING, pageable)).thenReturn(Page.empty(pageable));

        reportReviewService.reviewQueue(null, pageable);

        verify(reportRepository).findByStatus(DomainEnums.ReportStatus.PENDING, pageable);
    }

    @Test
    void reviewQueueDelegatesPagingToTheRepository() {
        Pageable pageable = PageRequest.of(0, 2);
        List<Report> reports = List.of(pendingReport(), pendingReport());
        when(reportRepository.findByStatus(DomainEnums.ReportStatus.PENDING, pageable))
                .thenReturn(new PageImpl<>(reports, pageable, 3));

        Page<ReportResponse> page = reportReviewService.reviewQueue(DomainEnums.ReportStatus.PENDING, pageable);

        assertThat(page.getContent()).hasSize(2);
        assertThat(page.getTotalElements()).isEqualTo(3);
    }

    @Test
    void dismissMarksReportDismissed() {
        when(reportRepository.findById("report-1")).thenReturn(Optional.of(pendingReport()));
        when(reportRepository.save(any(Report.class))).thenAnswer(inv -> inv.getArgument(0));

        ReportDecisionRequest request = new ReportDecisionRequest();
        request.setNotes("Not a real issue");

        ReportResponse response = reportReviewService.dismiss("ops-1", "report-1", request);

        assertThat(response.getStatus()).isEqualTo(DomainEnums.ReportStatus.DISMISSED);
        assertThat(response.getReviewerUserId()).isEqualTo("ops-1");
        assertThat(response.getResolutionNotes()).isEqualTo("Not a real issue");

        verify(auditLogService).record("ops-1", DomainEnums.AuditAction.REPORT_DISMISSED,
                DomainEnums.AuditEntityType.REPORT, "report-1", "Not a real issue");
    }

    @Test
    void actionRequiresNotes() {
        ReportDecisionRequest request = new ReportDecisionRequest();

        assertThatThrownBy(() -> reportReviewService.action("ops-1", "report-1", request))
                .isInstanceOf(InvalidReportDecisionException.class);

        verify(reportRepository, never()).save(any());
    }

    @Test
    void actionMarksReportActionedWhenNotesProvided() {
        when(reportRepository.findById("report-1")).thenReturn(Optional.of(pendingReport()));
        when(reportRepository.save(any(Report.class))).thenAnswer(inv -> inv.getArgument(0));

        ReportDecisionRequest request = new ReportDecisionRequest();
        request.setNotes("Profile removed for policy violation");

        ReportResponse response = reportReviewService.action("ops-1", "report-1", request);

        assertThat(response.getStatus()).isEqualTo(DomainEnums.ReportStatus.ACTIONED);
        verify(auditLogService).record("ops-1", DomainEnums.AuditAction.REPORT_ACTIONED,
                DomainEnums.AuditEntityType.REPORT, "report-1", "Profile removed for policy violation");
    }

    @Test
    void decideThrowsWhenReportMissing() {
        when(reportRepository.findById("missing")).thenReturn(Optional.empty());

        ReportDecisionRequest request = new ReportDecisionRequest();
        request.setNotes("notes");

        assertThatThrownBy(() -> reportReviewService.action("ops-1", "missing", request))
                .isInstanceOf(ReportNotFoundException.class);
    }

    @Test
    void decideThrowsWhenReportAlreadyResolved() {
        Report resolved = pendingReport();
        resolved.setStatus(DomainEnums.ReportStatus.DISMISSED);
        when(reportRepository.findById("report-1")).thenReturn(Optional.of(resolved));

        ReportDecisionRequest request = new ReportDecisionRequest();
        request.setNotes("notes");

        assertThatThrownBy(() -> reportReviewService.action("ops-1", "report-1", request))
                .isInstanceOf(InvalidReportDecisionException.class);

        verify(reportRepository, never()).save(any());
    }

    @Test
    void actionWithNoEnforcementDoesNotTouchTheReportedAccount() {
        when(reportRepository.findById("report-1")).thenReturn(Optional.of(pendingReport()));
        when(reportRepository.save(any(Report.class))).thenAnswer(inv -> inv.getArgument(0));

        ReportDecisionRequest request = new ReportDecisionRequest();
        request.setNotes("Logged only, no enforcement needed");

        reportReviewService.action("ops-1", "report-1", request);

        verify(userRepository, never()).save(any());
    }

    @Test
    void actionWithWarningRecordsAuditButDoesNotSuspendAccount() {
        when(reportRepository.findById("report-1")).thenReturn(Optional.of(pendingReport()));
        when(reportRepository.save(any(Report.class))).thenAnswer(inv -> inv.getArgument(0));
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(
                Profile.builder().id("profile-2").userId("user-2").build()));

        ReportDecisionRequest request = new ReportDecisionRequest();
        request.setNotes("First offense");
        request.setEnforcementAction(DomainEnums.ReportEnforcementAction.WARNING);

        ReportResponse response = reportReviewService.action("ops-1", "report-1", request);

        assertThat(response.getEnforcementAction()).isEqualTo(DomainEnums.ReportEnforcementAction.WARNING);
        verify(userRepository, never()).save(any());
        verify(auditLogService).record("ops-1", DomainEnums.AuditAction.CUSTOMER_ACCOUNT_WARNED,
                DomainEnums.AuditEntityType.USER, "user-2", "Warned due to report report-1");
    }

    @Test
    void actionWithSuspendAccountSuspendsRevokesSessionsAndRecordsAudit() {
        when(reportRepository.findById("report-1")).thenReturn(Optional.of(pendingReport()));
        when(reportRepository.save(any(Report.class))).thenAnswer(inv -> inv.getArgument(0));
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(
                Profile.builder().id("profile-2").userId("user-2").build()));
        User target = User.builder().id("user-2").accountStatus(DomainEnums.AccountStatus.ACTIVE).build();
        when(userRepository.findById("user-2")).thenReturn(Optional.of(target));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        ReportDecisionRequest request = new ReportDecisionRequest();
        request.setNotes("Repeated harassment");
        request.setEnforcementAction(DomainEnums.ReportEnforcementAction.SUSPEND_ACCOUNT);

        ReportResponse response = reportReviewService.action("ops-1", "report-1", request);

        assertThat(response.getEnforcementAction()).isEqualTo(DomainEnums.ReportEnforcementAction.SUSPEND_ACCOUNT);
        assertThat(target.getAccountStatus()).isEqualTo(DomainEnums.AccountStatus.SUSPENDED);
        assertThat(target.getTokensValidAfter()).isNotNull();
        verify(auditLogService).record("ops-1", DomainEnums.AuditAction.CUSTOMER_ACCOUNT_SUSPENDED,
                DomainEnums.AuditEntityType.USER, "user-2", "Suspended due to report report-1");
    }

    @Test
    void dismissNeverAppliesEnforcementEvenIfRequestSetsIt() {
        when(reportRepository.findById("report-1")).thenReturn(Optional.of(pendingReport()));
        when(reportRepository.save(any(Report.class))).thenAnswer(inv -> inv.getArgument(0));

        ReportDecisionRequest request = new ReportDecisionRequest();
        request.setNotes("Not upheld");
        request.setEnforcementAction(DomainEnums.ReportEnforcementAction.SUSPEND_ACCOUNT);

        ReportResponse response = reportReviewService.dismiss("ops-1", "report-1", request);

        assertThat(response.getEnforcementAction()).isEqualTo(DomainEnums.ReportEnforcementAction.NONE);
        verify(userRepository, never()).save(any());
    }
}
