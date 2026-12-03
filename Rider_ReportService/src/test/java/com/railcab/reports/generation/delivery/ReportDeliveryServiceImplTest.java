package com.railcab.reports.generation.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.railcab.reports.constants.EnumHelper.DeliveryStatus;
import com.railcab.reports.constants.EnumHelper.RetryStatus;
import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.generation.delivery.dto.DeliveryResult;
import com.railcab.reports.generation.delivery.sftp.ReportSftpDispatchService;
import com.railcab.reports.generation.delivery.storage.ReportArtifactStagingService;
import com.railcab.reports.generation.delivery.storage.ReportArtifactStagingService.StagedArtifact;
import com.railcab.reports.generation.metadata.model.ReportExecutionStep;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.generation.orchestration.ReportGenerationOrchestratorHelperImpl;
import com.railcab.reports.generation.storage.s3.S3Service;
import com.railcab.reports.notification.service.ReportCommunicationNotificationService;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;

class ReportDeliveryServiceImplTest {

    private S3Service s3;
    private ReportGenerationOrchestratorHelperImpl helper;
    private ReportCommunicationNotificationService notifier;
    private ReportArtifactStagingService staging;
    private ReportSftpDispatchService sftp;
    private ReportExecutionTracker tracker;
    private ReportDeliveryServiceImpl service;
    private SystemConfiguration conf;
    private ReportSpec spec;

    @BeforeEach
    void setUp() throws Exception {
        s3 = mock(S3Service.class);
        helper = mock(ReportGenerationOrchestratorHelperImpl.class);
        notifier = mock(ReportCommunicationNotificationService.class);
        staging = mock(ReportArtifactStagingService.class);
        sftp = mock(ReportSftpDispatchService.class);
        tracker = mock(ReportExecutionTracker.class);
        service = new ReportDeliveryServiceImpl(s3, helper, notifier, staging, sftp);
        conf = new SystemConfiguration();
        spec = new ReportSpec();
        spec.setEmailRecipients(List.of("a@example.com"));
        when(tracker.start(any(), anyString())).thenReturn(new ReportExecutionStep());
        when(staging.stageToS3("RIDES", "r.csv", "/tmp/r.csv", conf)).thenReturn(new StagedArtifact("s3://b/r.csv", 42));
        when(helper.extractS3ObjectKey("s3://b/r.csv")).thenReturn("r.csv");
        when(s3.generatePresignedUrl(eq("RIDES"), eq("r.csv"), any())).thenReturn("https://signed");
    }

    @Test
    void aStagedReportIsPublishedToSftpAndAnnouncedWithASignedLink() throws Exception {
        DeliveryResult result = service.sendToCommunicationChannelSync("RIDES", "r.csv", "/tmp/r.csv", spec, conf,
                tracker);

        assertThat(result.getDeliveryStatus()).isEqualTo(DeliveryStatus.SENT);
        assertThat(result.getFilePath()).isEqualTo("s3://b/r.csv");
        assertThat(result.getFileSize()).isEqualTo(42);
        verify(sftp).deliverFromS3IfConfigured(eq("RIDES"), eq("r.csv"), eq("s3://b/r.csv"), anyLong(), eq(spec),
                eq(conf), eq(tracker));
        verify(notifier).notifyReportGenerated(spec, "https://signed");
        verify(tracker).complete(any(), anyString());
    }

    @Test
    void failuresAfterStagingKeepTheUploadedStatusForRetry() throws Exception {
        doThrow(new IllegalStateException("sftp down")).when(sftp).deliverFromS3IfConfigured(anyString(), anyString(),
                anyString(), anyLong(), any(), any(), any());

        DeliveryResult result = service.sendToCommunicationChannelSync("RIDES", "r.csv", "/tmp/r.csv", spec, conf,
                tracker);

        assertThat(result.getDeliveryStatus()).isEqualTo(DeliveryStatus.UPLOADED);
        verify(notifier, never()).notifyReportGenerated(any(), anyString());
    }

    @Test
    void stagingFailuresLeaveTheResultWithoutADeliveryStatus() throws Exception {
        when(staging.stageToS3(anyString(), anyString(), anyString(), any())).thenThrow(new Exception("s3 down"));

        DeliveryResult result = service.sendToCommunicationChannelSync("RIDES", "other.csv", "/tmp/o.csv", spec, conf,
                tracker);

        assertThat(result.getDeliveryStatus()).isNull();
        assertThat(result.getFilePath()).isNull();
    }

    @Test
    void deliveryResultsAreCopiedOntoTheMetadata() {
        DeliveryResult result = new DeliveryResult();
        result.setDeliveryStatus(DeliveryStatus.FAILED);
        result.setFilePath("p");
        result.setFailureReason("why");
        result.setRetryable(true);
        result.setRetryStatus(RetryStatus.ELIGIBLE);
        ReportsMetadata metadata = new ReportsMetadata();

        service.applyDeliveryResult(metadata, result);

        assertThat(metadata.getDeliveryStatus()).isEqualTo(DeliveryStatus.FAILED);
        assertThat(metadata.getFilePath()).isEqualTo("p");
        assertThat(metadata.getFailureReason()).isEqualTo("why");
        assertThat(metadata.getRetryStatus()).isEqualTo(RetryStatus.ELIGIBLE);
        assertThat(metadata.getRetryable()).isTrue();
    }

    @Test
    void failureNotificationsAreForwardedAndGenericEmailIsANoOp() throws Exception {
        service.sendFailureNotification("RIDES", "r.csv", "CODE", "message", spec, conf);
        service.sendEmailGeneric("RIDES", "r.csv", new byte[0], "p", true, spec, conf);

        verify(notifier).notifyReportFailure(spec, "CODE", "message");
    }

    @Test
    void theCircuitBreakerFallbackMarksTheDeliveryRetryable() {
        DeliveryResult result = ReflectionTestUtils.invokeMethod(service, "deliveryFallback", "RIDES", "r.csv", "/tmp/r.csv",
                spec, conf, tracker, new IllegalStateException("open"));

        assertThat(result.getDeliveryStatus()).isEqualTo(DeliveryStatus.FAILED);
        assertThat(result.getFailureReason()).isEqualTo("open");
        assertThat(result.isRetryable()).isTrue();
        assertThat(result.getRetryStatus()).isEqualTo(RetryStatus.ELIGIBLE);
    }
}
