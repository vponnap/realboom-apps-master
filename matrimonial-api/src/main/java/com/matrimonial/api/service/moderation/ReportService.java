package com.matrimonial.api.service.moderation;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.Report;
import com.matrimonial.api.dto.ReportRequest;
import com.matrimonial.api.exception.InvalidReportException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.ReportRepository;
import com.matrimonial.api.service.ops.OpsNotificationService;
import com.matrimonial.api.service.profile.ProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class ReportService {

    private final ReportRepository reportRepository;
    private final ProfileRepository profileRepository;
    private final ProfileService profileService;
    private final OpsNotificationService opsNotificationService;

    public void reportProfile(String userId, ReportRequest request) {
        Profile reporter = profileService.findOwnProfileOrThrow(userId);
        if (reporter.getId().equals(request.getReportedProfileId())) {
            throw new InvalidReportException("You cannot report yourself");
        }
        profileRepository.findById(request.getReportedProfileId()).orElseThrow(ProfileNotFoundException::new);

        Report saved = reportRepository.save(Report.builder()
                .reporterProfileId(reporter.getId())
                .reportedProfileId(request.getReportedProfileId())
                .reason(request.getReason())
                .notes(request.getNotes())
                .status(DomainEnums.ReportStatus.PENDING)
                .createdAt(Instant.now())
                .build());

        opsNotificationService.notify(DomainEnums.OpsNotificationType.REPORT_PENDING,
                "A new report (" + request.getReason() + ") needs review", saved.getId());
    }
}
