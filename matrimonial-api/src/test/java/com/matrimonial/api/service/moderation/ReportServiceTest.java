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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    @Mock
    private ReportRepository reportRepository;

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private ProfileService profileService;

    @Mock
    private OpsNotificationService opsNotificationService;

    private ReportService reportService;

    @BeforeEach
    void setUp() {
        reportService = new ReportService(reportRepository, profileRepository, profileService, opsNotificationService);
    }

    @Test
    void reportProfileSavesPendingReport() {
        Profile reporter = Profile.builder().id("profile-1").build();
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(reporter);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(Profile.builder().id("profile-2").build()));
        when(reportRepository.save(any())).thenAnswer(invocation -> {
            Report report = invocation.getArgument(0);
            report.setId("report-1");
            return report;
        });

        ReportRequest request = new ReportRequest();
        request.setReportedProfileId("profile-2");
        request.setReason(DomainEnums.ReportReason.HARASSMENT);
        request.setNotes("Sent inappropriate messages");

        reportService.reportProfile("user-1", request);

        ArgumentCaptor<Report> captor = ArgumentCaptor.forClass(Report.class);
        verify(reportRepository).save(captor.capture());
        assertThat(captor.getValue().getReporterProfileId()).isEqualTo("profile-1");
        assertThat(captor.getValue().getReportedProfileId()).isEqualTo("profile-2");
        assertThat(captor.getValue().getReason()).isEqualTo(DomainEnums.ReportReason.HARASSMENT);
        assertThat(captor.getValue().getStatus()).isEqualTo(DomainEnums.ReportStatus.PENDING);
    }

    @Test
    void reportProfileRejectsSelfReport() {
        Profile reporter = Profile.builder().id("profile-1").build();
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(reporter);

        ReportRequest request = new ReportRequest();
        request.setReportedProfileId("profile-1");
        request.setReason(DomainEnums.ReportReason.OTHER);

        assertThatThrownBy(() -> reportService.reportProfile("user-1", request))
                .isInstanceOf(InvalidReportException.class);

        verify(reportRepository, never()).save(any());
    }

    @Test
    void reportProfileThrowsWhenTargetMissing() {
        Profile reporter = Profile.builder().id("profile-1").build();
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(reporter);
        when(profileRepository.findById("missing")).thenReturn(Optional.empty());

        ReportRequest request = new ReportRequest();
        request.setReportedProfileId("missing");
        request.setReason(DomainEnums.ReportReason.OTHER);

        assertThatThrownBy(() -> reportService.reportProfile("user-1", request))
                .isInstanceOf(ProfileNotFoundException.class);
    }
}
