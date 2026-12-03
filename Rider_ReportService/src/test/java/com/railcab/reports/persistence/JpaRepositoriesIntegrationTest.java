package com.railcab.reports.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.railcab.reports.ReportsApplication;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.RetryStatus;
import com.railcab.reports.execution.queue.repository.ReportLockRepository;
import com.railcab.reports.generation.manual.queue.MerchantReportBatch;
import com.railcab.reports.generation.manual.queue.MerchantReportJob;
import com.railcab.reports.constants.EnumHelper.MerchantSelectionType;
import com.railcab.reports.generation.manual.queue.repository.MerchantReportBatchRepository;
import com.railcab.reports.generation.manual.queue.repository.MerchantReportJobRepository;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.generation.storage.file.repository.FileUploadMetadataRepository;
import com.railcab.reports.notification.model.Notification;
import com.railcab.reports.notification.repository.NotificationRepository;
import com.railcab.reports.setup.audit.model.AuditLogEntry;
import com.railcab.reports.setup.audit.repository.AuditLogEntryRepository;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.customfield.model.CustomFieldConfigHistory;
import com.railcab.reports.setup.customfield.repository.CustomFieldConfigHistoryRepository;
import com.railcab.reports.setup.customfield.repository.CustomFieldConfigRepository;
import com.railcab.reports.setup.merchant.model.MerchantDirectoryEntry;
import com.railcab.reports.setup.merchant.repository.MerchantDirectoryRepository;
import com.railcab.reports.setup.merchant.repository.MerchantDirectorySearchFilter;
import com.railcab.reports.setup.reportsconfig.model.ReportSpecHistory;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.repository.ReportSpecHistoryRepository;
import com.railcab.reports.setup.reportsconfig.repository.ReportsConfigurationRepository;
import com.railcab.reports.setup.systemconfig.model.SystemConfigHistory;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.systemconfig.model.TempStorage;
import com.railcab.reports.setup.systemconfig.repository.SystemConfigHistoryRepository;
import com.railcab.reports.setup.systemconfig.repository.SystemConfigurationRepository;
import com.railcab.reports.setup.systemconfig.repository.TempStorageRepository;
import com.railcab.reports.setup.templateconfig.model.TemplateConfigHistory;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigHistoryRepository;
import com.railcab.reports.tenant.TenantContext;
import com.railcab.reports.testsupport.Populator;

/**
 * Every relational repository adapter on a real PostgreSQL (embedded): each repository's save and lookup methods run
 * against the migrated schema, values round-trip, claim/requeue queries change the right rows, and an organization
 * never sees another organization's rows.
 */
@SpringBootTest(classes = ReportsApplication.class, webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"spring.profiles.active=test,jpa"})
class JpaRepositoriesIntegrationTest {

    private static final String ORG = "jpa-org";
    private static final String OTHER_ORG = "jpa-other-org";

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws Exception {
        String url = EmbeddedDatabases.freshPostgresDatabase("reports_jpa_repositories");
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
    }

    @Autowired
    private PlatformTransactionManager transactionManager;
    private TransactionTemplate tx;
    @Autowired
    private MerchantDirectoryRepository merchants;
    @Autowired
    private ReportsMetadataRepository metadata;
    @Autowired
    private MerchantReportJobRepository jobs;
    @Autowired
    private MerchantReportBatchRepository batches;
    @Autowired
    private ReportLockRepository locks;
    @Autowired
    private FileUploadMetadataRepository files;
    @Autowired
    private NotificationRepository notifications;
    @Autowired
    private AuditLogEntryRepository audits;
    @Autowired
    private CustomFieldConfigRepository customFields;
    @Autowired
    private CustomFieldConfigHistoryRepository customFieldHistory;
    @Autowired
    private ReportsConfigurationRepository reportsConfigs;
    @Autowired
    private ReportSpecHistoryRepository specHistory;
    @Autowired
    private SystemConfigurationRepository systemConfigs;
    @Autowired
    private SystemConfigHistoryRepository systemHistory;
    @Autowired
    private TempStorageRepository tempStorage;
    @Autowired
    private TemplateConfigHistoryRepository templateHistory;

    @org.junit.jupiter.api.BeforeEach
    void transactions() {
        tx = new TransactionTemplate(transactionManager);
    }

    private static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID();
    }

    private static void inOrg(Runnable action) {
        TenantContext.runAs(ORG, action);
    }

    private static <T> T inOrg(Supplier<T> action) {
        return TenantContext.callAs(ORG, action);
    }

    private static <T> T populated(Class<T> type, Consumer<T> tweak) {
        T bean = Populator.populated(type);
        tweak.accept(bean);
        return bean;
    }

    @Test
    void merchantDirectoryRoundTripsSearchesAndPages() {
        String product = unique("PROD");
        inOrg(() -> {
            for (String mid : List.of("m1", "m2", "m3")) {
                MerchantDirectoryEntry e = populated(MerchantDirectoryEntry.class, x -> {
                    x.setId(null);
                    x.setOwnerTenantId(null);
                    x.setProductName(product);
                    x.setMid(mid);
                    x.setMerchantId("id-" + mid);
                    x.setMerchantName("Name " + mid);
                });
                MerchantDirectoryEntry saved = merchants.save(e);
                assertThat(saved.getId()).isNotNull();
                assertThat(saved.getMerchantVpa()).isEqualTo(e.getMerchantVpa());
            }
            assertThat(merchants.findAllMidsByProductName(product)).containsExactlyInAnyOrder("m1", "m2", "m3");
            assertThat(merchants.findAllMids()).contains("m1");
            assertThat(merchants.findByProductNameAndMid(product, "m2")).isPresent();
            MerchantDirectoryEntry m2 = merchants.findByProductNameAndMid(product, "m2").orElseThrow();
            m2.setMerchantName("Renamed");
            assertThat(merchants.update(m2).getMerchantName()).isEqualTo("Renamed");
            assertThat(merchants.findByIdentity(m2.getId(), product)).isPresent();
            assertThat(merchants.findByIdentity("id-m3", product)).isPresent();
            assertThat(merchants.findByIdentity("m1", product)).isPresent();
            assertThat(merchants.findByIdentity("id-m1", null)).isPresent();
            assertThat(merchants.findByIdentity("m1", null)).isPresent();
            assertThat(merchants.findByIdentity("nope", product)).isEmpty();
            assertThat(merchants.search(new MerchantDirectorySearchFilter(product, null, null, "Renamed", null, null, null,
                    null), 0, 10)).hasSize(1);
            assertThat(merchants.search(new MerchantDirectorySearchFilter(product, null, null, null, null, null, null,
                    null), 0, 2)).hasSize(2);
            assertThat(merchants.findPageByProductNameAfterMid(product, null, 2)).extracting(MerchantDirectoryEntry::getMid)
                    .containsExactly("m1", "m2");
            assertThat(merchants.findPageByProductNameAfterMid(product, "m2", 5))
                    .extracting(MerchantDirectoryEntry::getMid).containsExactly("m3");
        });
        TenantContext.runAs(OTHER_ORG, () -> assertThat(merchants.findAllMidsByProductName(product)).isEmpty());
    }

    @Test
    void reportsMetadataSaveUpdateClaimAndRequeue() {
        inOrg(() -> {
            String product = unique("PROD");
            Instant queued = Instant.now().minusSeconds(600);
            ReportsMetadata m = populated(ReportsMetadata.class, x -> {
                x.setId(null);
                x.setProductName(product);
                x.setReportCode("RC1");
                x.setReportFormat(ReportFormatEnum.CSV);
                x.setProcessingStatus(ProcessingStatus.QUEUED);
                x.setQueuedAt(queued);
                x.setExecutionStartTime(null);
                x.setRetryable(true);
                x.setRetryStatus(RetryStatus.ELIGIBLE);
                x.setAttemptCount(1);
                x.setMaxRetries(3);
            });
            ReportsMetadata saved = metadata.save(m);
            assertThat(saved.getId()).isNotNull();
            assertThat(metadata.findById(saved.getId())).isPresent();

            assertThat(metadata.findRetryCandidates()).extracting(ReportsMetadata::getId).contains(saved.getId());
            assertThat(metadata.findQueuedBetween(queued.minusSeconds(1), queued.plusSeconds(1)))
                    .extracting(ReportsMetadata::getId).contains(saved.getId());
            assertThat(metadata.existsActiveInProgressByProductAndReportCode(product, "RC1")).isFalse();

            Optional<ReportsMetadata> notEligible = metadata.claimNextQueuedJob(10, c -> false);
            assertThat(notEligible).isEmpty();
            Optional<ReportsMetadata> claimed = metadata.claimNextQueuedJob(50, c -> product.equals(c.getProductName()));
            assertThat(claimed).isPresent();
            assertThat(claimed.get().getProcessingStatus()).isEqualTo(ProcessingStatus.IN_PROGRESS);
            assertThat(metadata.existsActiveInProgressByProductAndReportCode(product, "RC1")).isTrue();
            assertThat(metadata.countInProgressByFormat(ReportFormatEnum.CSV)).isGreaterThanOrEqualTo(1);

            metadata.requeueInProgressById(saved.getId());
            assertThat(metadata.findById(saved.getId()).orElseThrow().getProcessingStatus())
                    .isEqualTo(ProcessingStatus.QUEUED);
            // a job that is not in progress is left alone
            metadata.requeueInProgressById(saved.getId());

            assertThat(metadata.claimNextQueuedJob(50, c -> product.equals(c.getProductName()))).isPresent();
            metadata.requeueStaleInProgressJobs(Instant.now().plusSeconds(60));
            ReportsMetadata requeued = metadata.findById(saved.getId()).orElseThrow();
            assertThat(requeued.getProcessingStatus()).isEqualTo(ProcessingStatus.QUEUED);
            assertThat(requeued.getExecutionStartTime()).isNull();

            requeued.setFailureReason("boom");
            assertThat(metadata.update(requeued).getFailureReason()).isEqualTo("boom");
            ReportsMetadata fresh = Populator.populated(ReportsMetadata.class);
            fresh.setId(null);
            fresh.setProcessingStatus(ProcessingStatus.SUCCESS);
            assertThat(metadata.update(fresh).getId()).isNotNull();
            return null;
        });
    }

    @Test
    void merchantJobsAndBatchesClaimCompleteFailAndCleanUp() {
        inOrg(() -> {
            String batchId = unique("batch");
            MerchantReportJob j1 = populated(MerchantReportJob.class, x -> {
                x.setId(null);
                x.setOwnerTenantId(null);
                x.setBatchId(batchId);
                x.setStatus(ProcessingStatus.QUEUED);
                x.setQueuedAt(Instant.now().minusSeconds(100));
            });
            MerchantReportJob j2 = populated(MerchantReportJob.class, x -> {
                x.setId(null);
                x.setOwnerTenantId(null);
                x.setBatchId(batchId);
                x.setStatus(ProcessingStatus.QUEUED);
                x.setQueuedAt(Instant.now().minusSeconds(50));
            });
            jobs.insertAll(null);
            jobs.insertAll(List.of());
            jobs.insertAll(List.of(j1, j2));
            assertThat(jobs.existsActiveByBatchId(batchId)).isTrue();
            assertThat(jobs.existsFailedByBatchId(batchId)).isFalse();

            MerchantReportJob first = tx.execute(st -> jobs.claimNextQueuedJob()).orElseThrow();
            assertThat(first.getBatchId()).isEqualTo(batchId);
            MerchantReportJob second = tx.execute(st -> jobs.claimNextQueuedJob()).orElseThrow();
            assertThat(second.getId()).isNotEqualTo(first.getId());
            Optional<MerchantReportJob> none = tx.execute(st -> jobs.claimNextQueuedJob());
            assertThat(none).isEmpty();

            tx.executeWithoutResult(st -> jobs.markCompleted(first.getId(), Instant.now(), 10L, Instant.now().plusSeconds(60)));
            tx.executeWithoutResult(st -> jobs.markFailed(second.getId(), Instant.now(), 20L, "bad",
                    Instant.now().plusSeconds(60)));
            assertThat(jobs.existsActiveByBatchId(batchId)).isFalse();
            assertThat(jobs.existsFailedByBatchId(batchId)).isTrue();

            tx.executeWithoutResult(st -> jobs.requeue(second.getId()));
            assertThat(jobs.existsActiveByBatchId(batchId)).isTrue();
            tx.execute(st -> jobs.claimNextQueuedJob());
            tx.executeWithoutResult(st -> jobs.requeueStaleInProgressJobs(Instant.now().plusSeconds(10)));
            assertThat(jobs.existsActiveByBatchId(batchId)).isTrue();

            long deletedJobs = tx.execute(st -> jobs.deleteByStatusAndCompletedAtBefore(ProcessingStatus.SUCCESS, Instant.now().plusSeconds(10)));
            assertThat(deletedJobs)
                    .isGreaterThanOrEqualTo(1);

            MerchantReportBatch batch = populated(MerchantReportBatch.class, x -> {
                x.setId(unique("batch"));
                x.setOwnerTenantId(null);
                x.setStatus(ProcessingStatus.QUEUED);
                x.setSelectionType(MerchantSelectionType.ALL.name());
                x.setCreatedAt(Instant.now().minusSeconds(10));
                x.setRequest(null);
                x.setReportSpec(null);
            });
            MerchantReportBatch inserted = batches.insert(batch);
            assertThat(inserted).isSameAs(batch);
            MerchantReportBatch claimed = tx.execute(st -> batches.claimNextQueuedAllBatch()).orElseThrow();
            assertThat(claimed.getId()).isNotNull();
            Optional<MerchantReportBatch> noneBatch = tx.execute(st -> batches.claimNextQueuedAllBatch());
            assertThat(noneBatch).isEmpty();
            assertThat(batches.findById(claimed.getId())).isPresent();
            assertThat(batches.existsByIdAndStatus(claimed.getId(), ProcessingStatus.IN_PROGRESS)).isTrue();

            Instant done = Instant.now().minusSeconds(5);
            batches.updateBatchProgress(claimed.getId(), "cursor-x", 10, 4, ProcessingStatus.SUCCESS, done,
                    Instant.now().plusSeconds(100));
            MerchantReportBatch updated = batches.findById(claimed.getId()).orElseThrow();
            assertThat(updated.getBuildCursorMerchantId()).isEqualTo("cursor-x");
            assertThat(updated.getTotalMerchants()).isEqualTo(10);
            assertThat(updated.getQueuedMerchants()).isEqualTo(4);
            assertThat(updated.getStatus()).isEqualTo(ProcessingStatus.SUCCESS);
            // all-null progress leaves the row untouched
            batches.updateBatchProgress(claimed.getId(), null, null, null, null, null, null);
            batches.updateBatchProgress("missing-batch", "c", 1, 1, ProcessingStatus.SUCCESS, done, done);
            assertThat(batches.findById(claimed.getId()).orElseThrow().getBuildCursorMerchantId()).isEqualTo("cursor-x");

            Instant newExpiry = Instant.now().plusSeconds(500);
            batches.updateExpiresAtIfStatus(claimed.getId(), ProcessingStatus.FAILED, newExpiry);
            assertThat(batches.findById(claimed.getId()).orElseThrow().getExpiresAt()).isNotEqualTo(newExpiry);
            batches.updateExpiresAtIfStatus(claimed.getId(), ProcessingStatus.SUCCESS, newExpiry);
            long deletedBatches = tx.execute(st -> batches.deleteByStatusAndBuildCompletedAtBefore(ProcessingStatus.SUCCESS, Instant.now()));
            assertThat(deletedBatches)
                    .isGreaterThanOrEqualTo(1);
            return null;
        });
    }

    @Test
    void reportLockIsExclusiveUntilReleasedOrExpired() {
        inOrg(() -> {
            String key = unique("lock");
            assertThat(locks.tryAcquire(key, Duration.ofMinutes(5))).isTrue();
            assertThat(locks.tryAcquire(key, Duration.ofMinutes(5))).isFalse();
            locks.release(key);
            assertThat(locks.tryAcquire(key, Duration.ofMinutes(5))).isTrue();
            locks.release(key);
            String expiring = unique("lock");
            assertThat(locks.tryAcquire(expiring, Duration.ofMillis(-1))).isTrue();
            assertThat(locks.tryAcquire(expiring, Duration.ofMinutes(1))).isTrue();
            return null;
        });
    }

    @Test
    void fileUploadMetadataLookups() {
        inOrg(() -> {
            String product = unique("PROD");
            FileUploadMetadata m = populated(FileUploadMetadata.class, x -> {
                x.setId(null);
                x.setProductName(product);
                x.setFileName("logo.png");
            });
            FileUploadMetadata saved = files.save(m);
            assertThat(saved.getId()).isNotNull();
            assertThat(files.findByFileName("logo.png")).isPresent();
            assertThat(files.findByProductNameAndFileName(product, "logo.png")).isPresent();
            assertThat(files.findByProductNameAndFileName(product, "other.png")).isEmpty();
            assertThat(files.findByProductName(product)).isPresent();
            assertThat(files.findAllByCommunicationChannelIn(List.of("EMAIL"))).isEmpty();
            return null;
        });
    }

    @Test
    void notificationsAndAuditEntries() {
        inOrg(() -> {
            String user = unique("user");
            Notification unread = Notification.builder().userId(user).title("t").message("m").module("mod").type("INFO")
                    .read(false).createdAt(Instant.now()).build();
            Notification created = notifications.create(unread);
            assertThat(created.getId()).isNotNull();
            assertThat(notifications.findUnreadByUserId(user)).hasSize(1);
            created.setRead(true);
            assertThat(notifications.update(created).isRead()).isTrue();
            assertThat(notifications.findUnreadByUserId(user)).isEmpty();
            assertThat(notifications.findById(created.getId())).isPresent();

            AuditLogEntry entry = populated(AuditLogEntry.class, x -> x.setId(null));
            AuditLogEntry saved = audits.save(entry);
            assertThat(saved.getId()).isNotNull();
            assertThat(audits.findById(saved.getId())).isPresent();
            assertThat(audits.findById("missing")).isEmpty();
            return null;
        });
    }

    @Test
    void customFieldConfigAndHistory() {
        inOrg(() -> {
            String product = unique("PROD");
            CustomFieldConfig c = populated(CustomFieldConfig.class, x -> {
                x.setId(null);
                x.setProductName(product);
                x.setIsDeleted(false);
                x.setIsLatest(true);
            });
            CustomFieldConfig saved = customFields.save(c);
            assertThat(customFields.findById(saved.getId())).isPresent();
            assertThat(customFields.findByProductName(product)).isPresent();
            assertThat(customFields.findByIdActiveLatest(saved.getId())).isPresent();
            assertThat(customFields.findByProductNameActiveLatest(product)).isPresent();
            assertThat(customFields.findAllActiveLatest()).extracting(CustomFieldConfig::getId).contains(saved.getId());
            saved.setIsLatest(false);
            customFields.update(saved);
            assertThat(customFields.findByIdActiveLatest(saved.getId())).isEmpty();

            CustomFieldConfigHistory history = populated(CustomFieldConfigHistory.class, x -> x.setId(null));
            assertThat(customFieldHistory.save(history)).isNotNull();
            return null;
        });
    }

    @Test
    void reportsConfigurationAndSpecHistory() {
        inOrg(() -> {
            String product = unique("PROD");
            ReportsConfiguration c = populated(ReportsConfiguration.class, x -> {
                x.setId(null);
                x.setProductName(product);
                x.setIsDeleted(false);
                x.setReportSpecifications(null);
            });
            ReportsConfiguration saved = reportsConfigs.save(c);
            assertThat(reportsConfigs.findByIdNotDeleted(saved.getId())).isPresent();
            assertThat(reportsConfigs.findByProductName(product)).isPresent();
            assertThat(reportsConfigs.findByProductNameActive(product)).isPresent();
            assertThat(reportsConfigs.findAllNotDeleted()).extracting(ReportsConfiguration::getId).contains(saved.getId());
            assertThat(reportsConfigs.findAll()).isNotEmpty();
            assertThat(reportsConfigs.findByReportCode("none")).isEmpty();
            assertThat(reportsConfigs.findByProductNameAndReportCode(product, "none")).isEmpty();
            assertThat(reportsConfigs.findByProductNameAndOutputFileName(product, "none")).isEmpty();
            saved.setIsDeleted(true);
            reportsConfigs.update(saved);
            assertThat(reportsConfigs.findByIdNotDeleted(saved.getId())).isEmpty();

            ReportSpecHistory h = populated(ReportSpecHistory.class, x -> {
                x.setReportCode("RC-H");
                x.setProductName(product);
                x.setVersion(7);
            });
            specHistory.save(h);
            assertThat(specHistory.findByReportCodeAndVersion("RC-H", 7)).isPresent();
            assertThat(specHistory.findByReportCodeAndProductNameAndVersion("RC-H", product, 7)).isPresent();
            assertThat(specHistory.findByReportCodeAndProductNameAndVersion("RC-H", product, 8)).isEmpty();
            return null;
        });
    }

    @Test
    void systemConfigurationHistoryAndTempStorage() {
        inOrg(() -> {
            String product = unique("PROD");
            String endpoint = unique("/endpoint");
            SystemConfiguration c = populated(SystemConfiguration.class, x -> {
                x.setId(null);
                x.setProductName(product);
                x.setIsDeleted(false);
                x.setActive(true);
                x.setMerchantConfigEndpoint(endpoint);
            });
            SystemConfiguration saved = systemConfigs.save(c);
            assertThat(systemConfigs.findByProductName(product)).isPresent();
            assertThat(systemConfigs.findById(saved.getId())).isPresent();
            assertThat(systemConfigs.findByIdNotDeleted(saved.getId())).isPresent();
            assertThat(systemConfigs.findByProductNameNotDeleted(product)).isPresent();
            assertThat(systemConfigs.findAllNotDeleted()).extracting(SystemConfiguration::getId).contains(saved.getId());
            assertThat(systemConfigs.findAllByProductNameNotDeleted(product)).hasSize(1);
            assertThat(systemConfigs.findByMerchantConfigEndpointActiveNotDeleted(endpoint)).isPresent();
            assertThat(systemConfigs.findAll()).isNotEmpty();
            saved.setActive(false);
            systemConfigs.update(saved);
            assertThat(systemConfigs.findByMerchantConfigEndpointActiveNotDeleted(endpoint)).isEmpty();

            SystemConfigHistory h = populated(SystemConfigHistory.class, x -> {
                x.setId(null);
                x.setProductName(product);
                x.setVersion(2);
            });
            systemHistory.save(h);
            assertThat(systemHistory.findByProductNameAndVersion(product, 2)).isPresent();
            assertThat(systemHistory.findByProductNameAndVersion(product, 3)).isEmpty();

            TempStorage t = populated(TempStorage.class, x -> x.setId(null));
            TempStorage savedTemp = tempStorage.save(t);
            assertThat(tempStorage.findById(savedTemp.getId())).isPresent();
            return null;
        });
    }

    @Test
    void templateConfigHistory() {
        inOrg(() -> {
            String templateId = unique("tpl");
            TemplateConfigHistory h = populated(TemplateConfigHistory.class, x -> {
                                x.setTemplateId(templateId);
                x.setVersion(4);
            });
            templateHistory.save(h);
            assertThat(templateHistory.findByTemplateIdAndVersion(templateId, 4)).isPresent();
            assertThat(templateHistory.findByTemplateIdAndVersion(templateId, 5)).isEmpty();
            return null;
        });
    }
}
