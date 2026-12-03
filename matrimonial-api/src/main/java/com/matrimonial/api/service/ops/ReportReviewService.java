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
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class ReportReviewService {

    private final ReportRepository reportRepository;
    private final ProfileRepository profileRepository;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;
    private final com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;

    public Page<ReportResponse> reviewQueue(DomainEnums.ReportStatus status, Pageable pageable) {
        DomainEnums.ReportStatus effectiveStatus = status != null ? status : DomainEnums.ReportStatus.PENDING;
        return organizationVisibility.keepVisible(reportRepository.findByStatus(effectiveStatus, pageable), pageable,
                report -> organizationVisibility.callerCanSeeProfileId(report.getReportedProfileId())).map(this::toResponse);
    }

    public ReportResponse dismiss(String reviewerUserId, String reportId, ReportDecisionRequest request) {
        return decide(reviewerUserId, reportId, DomainEnums.ReportStatus.DISMISSED, request.getNotes(), DomainEnums.ReportEnforcementAction.NONE);
    }

    public ReportResponse action(String reviewerUserId, String reportId, ReportDecisionRequest request) {
        if (request.getNotes() == null || request.getNotes().isBlank()) {
            throw new InvalidReportDecisionException("A reason is required to action a report");
        }
        DomainEnums.ReportEnforcementAction enforcementAction = request.getEnforcementAction() != null
                ? request.getEnforcementAction() : DomainEnums.ReportEnforcementAction.NONE;
        return decide(reviewerUserId, reportId, DomainEnums.ReportStatus.ACTIONED, request.getNotes(), enforcementAction);
    }

    private ReportResponse decide(String reviewerUserId, String reportId, DomainEnums.ReportStatus decision,
                                   String resolutionNotes, DomainEnums.ReportEnforcementAction enforcementAction) {
        Report report = reportRepository.findById(reportId)
                .filter(found -> organizationVisibility.callerCanSeeProfileId(found.getReportedProfileId()))
                .orElseThrow(ReportNotFoundException::new);
        if (report.getStatus() != DomainEnums.ReportStatus.PENDING) {
            throw new InvalidReportDecisionException("Only a pending report can be resolved");
        }

        report.setStatus(decision);
        report.setReviewerUserId(reviewerUserId);
        report.setReviewedAt(Instant.now());
        report.setResolutionNotes(resolutionNotes);
        report.setEnforcementAction(enforcementAction);

        Report saved = reportRepository.save(report);

        auditLogService.record(reviewerUserId,
                decision == DomainEnums.ReportStatus.ACTIONED ? DomainEnums.AuditAction.REPORT_ACTIONED : DomainEnums.AuditAction.REPORT_DISMISSED,
                DomainEnums.AuditEntityType.REPORT, reportId, resolutionNotes);

        if (decision == DomainEnums.ReportStatus.ACTIONED) {
            applyEnforcement(reviewerUserId, saved, enforcementAction);
        }

        return toResponse(saved);
    }

    /**
     * The real consequence behind a report's ACTIONED status - without this, "action" was
     * indistinguishable from just writing notes. SUSPEND_ACCOUNT mirrors AccountService's own
     * hard-suspension pattern: flips AccountStatus, bumps tokensValidAfter so the reported
     * user's already-issued JWT is rejected on their very next request (not just future
     * logins), and revokes their active sessions outright.
     */
    private void applyEnforcement(String reviewerUserId, Report report, DomainEnums.ReportEnforcementAction enforcementAction) {
        if (enforcementAction == null || enforcementAction == DomainEnums.ReportEnforcementAction.NONE) {
            return;
        }

        Profile reportedProfile = profileRepository.findById(report.getReportedProfileId()).orElse(null);
        if (reportedProfile == null) {
            return;
        }
        String targetUserId = reportedProfile.getUserId();

        if (enforcementAction == DomainEnums.ReportEnforcementAction.SUSPEND_ACCOUNT) {
            User target = userRepository.findById(targetUserId).orElse(null);
            if (target == null) {
                return;
            }
            Instant now = Instant.now();
            target.setAccountStatus(DomainEnums.AccountStatus.SUSPENDED);
            target.setTokensValidAfter(now);
            target.setUpdatedAt(now);
            userRepository.save(target);

            auditLogService.record(reviewerUserId, DomainEnums.AuditAction.CUSTOMER_ACCOUNT_SUSPENDED,
                    DomainEnums.AuditEntityType.USER, targetUserId, "Suspended due to report " + report.getId());
        } else {
            auditLogService.record(reviewerUserId, DomainEnums.AuditAction.CUSTOMER_ACCOUNT_WARNED,
                    DomainEnums.AuditEntityType.USER, targetUserId, "Warned due to report " + report.getId());
        }
    }

    private ReportResponse toResponse(Report report) {
        return ReportResponse.builder()
                .id(report.getId())
                .reporterProfileId(report.getReporterProfileId())
                .reportedProfileId(report.getReportedProfileId())
                .reason(report.getReason())
                .notes(report.getNotes())
                .status(report.getStatus())
                .createdAt(report.getCreatedAt())
                .reviewerUserId(report.getReviewerUserId())
                .reviewedAt(report.getReviewedAt())
                .resolutionNotes(report.getResolutionNotes())
                .enforcementAction(report.getEnforcementAction())
                .build();
    }
}
