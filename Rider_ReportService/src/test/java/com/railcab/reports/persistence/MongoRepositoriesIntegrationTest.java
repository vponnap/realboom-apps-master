package com.railcab.reports.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import org.bson.Document;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.FindAndReplaceOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.EnumHelper.MerchantSelectionType;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.RetryStatus;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.execution.queue.repository.mongo.ReportLockMongoRepositoryAdapter;
import com.railcab.reports.generation.manual.queue.MerchantReportBatch;
import com.railcab.reports.generation.manual.queue.MerchantReportJob;
import com.railcab.reports.generation.manual.queue.repository.mongo.MerchantReportBatchMongoRepositoryAdapter;
import com.railcab.reports.generation.manual.queue.repository.mongo.MerchantReportJobMongoRepositoryAdapter;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.generation.metadata.repository.mongo.ReportsMetadataMongoRepositoryAdapter;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.generation.storage.file.repository.mongo.FileUploadMetadataMongoRepositoryAdapter;
import com.railcab.reports.mongo.ReportsMongoTemplate;
import com.railcab.reports.notification.model.Notification;
import com.railcab.reports.notification.repository.mongo.NotificationMongoRepositoryAdapter;
import com.railcab.reports.search.ReportsSearchIndexer;
import com.railcab.reports.setup.audit.model.AuditLogEntry;
import com.railcab.reports.setup.audit.repository.mongo.AuditLogEntryMongoRepositoryAdapter;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.customfield.model.CustomFieldConfigHistory;
import com.railcab.reports.setup.customfield.repository.mongo.CustomFieldConfigHistoryMongoRepositoryAdapter;
import com.railcab.reports.setup.customfield.repository.mongo.CustomFieldConfigMongoRepositoryAdapter;
import com.railcab.reports.setup.merchant.model.MerchantDirectoryEntry;
import com.railcab.reports.setup.merchant.repository.MerchantDirectorySearchFilter;
import com.railcab.reports.setup.merchant.repository.mongo.MerchantDirectoryMongoRepositoryAdapter;
import com.railcab.reports.setup.reportsconfig.model.ReportSpecHistory;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.repository.mongo.ReportSpecHistoryMongoRepositoryAdapter;
import com.railcab.reports.setup.reportsconfig.repository.mongo.ReportsConfigurationMongoRepositoryAdapter;
import com.railcab.reports.setup.systemconfig.model.SystemConfigHistory;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.systemconfig.model.TempStorage;
import com.railcab.reports.setup.systemconfig.repository.mongo.SystemConfigHistoryMongoRepositoryAdapter;
import com.railcab.reports.setup.systemconfig.repository.mongo.SystemConfigurationMongoRepositoryAdapter;
import com.railcab.reports.setup.systemconfig.repository.mongo.TempStorageMongoRepositoryAdapter;
import com.railcab.reports.setup.templateconfig.model.TemplateConfigHistory;
import com.railcab.reports.setup.templateconfig.repository.mongo.TemplateConfigHistoryMongoRepositoryAdapter;
import com.railcab.reports.tenant.TenantContext;
import com.railcab.reports.tenant.mongo.TenantScopedMongoTemplate;
import com.railcab.reports.testsupport.Populator;

/**
 * Every MongoDB repository adapter and the tenant-scoped template on a real MongoDB (embedded): queries return what was
 * written, claim/requeue updates change the right documents, and an organization never sees another organization's
 * documents.
 */
class MongoRepositoriesIntegrationTest {

    private static final String ORG = "mongo-org";
    private static final String OTHER = "mongo-other-org";

    private static TenantScopedMongoTemplate mongo;
    private static ObjectProvider<MongoTemplate> noSecondary;

    @BeforeAll
    static void connect() {
        mongo = new TenantScopedMongoTemplate(
                new SimpleMongoClientDatabaseFactory(EmbeddedDatabases.mongoUri() + "/mongo_repositories_test"));
        noSecondary = new StaticListableBeanFactory().getBeanProvider(MongoTemplate.class);
    }

    private static <T> ReportsMongoTemplate<T> template() {
        return new ReportsMongoTemplate<>(mongo, noSecondary, mock(ReportsSearchIndexer.class), new ObjectMapper());
    }

    private static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID();
    }

    private static <T> T populated(Class<T> type, Consumer<T> tweak) {
        T bean = Populator.populated(type);
        tweak.accept(bean);
        return bean;
    }

    @Test
    void merchantDirectory() {
        MerchantDirectoryMongoRepositoryAdapter repo = new MerchantDirectoryMongoRepositoryAdapter(template());
        String product = unique("PROD");
        TenantContext.runAs(ORG, () -> {
            for (String mid : List.of("m1", "m2", "m3")) {
                repo.save(populated(MerchantDirectoryEntry.class, x -> {
                    x.setId(null);
                    x.setOwnerTenantId(null);
                    x.setProductName(product);
                    x.setMid(mid);
                    x.setMerchantId("id-" + mid);
                    x.setMerchantName("Name " + mid);
                }));
            }
            MerchantDirectoryEntry m2 = repo.findByProductNameAndMid(product, "m2").orElseThrow();
            m2.setMerchantName("Renamed");
            repo.update(m2);
            assertThat(repo.findByIdentity("id-m2", product).orElseThrow().getMerchantName()).isEqualTo("Renamed");
            assertThat(repo.findAllMidsByProductName(product)).containsExactlyInAnyOrder("m1", "m2", "m3");
            assertThat(repo.findAllMids()).contains("m1");
            assertThat(repo.search(new MerchantDirectorySearchFilter(product, null, null, "Renamed", null, null, null, null),
                    0, 10)).hasSize(1);
            assertThat(repo.findPageByProductNameAfterMid(product, "m1", 5)).hasSize(2);
        });
        TenantContext.runAs(OTHER, () -> assertThat(repo.findAllMidsByProductName(product)).isEmpty());
    }

    @Test
    void reportsMetadataClaimAndRequeue() {
        ReportsMetadataMongoRepositoryAdapter repo = new ReportsMetadataMongoRepositoryAdapter(template(), mongo);
        String product = unique("PROD");
        TenantContext.runAs(ORG, () -> {
            Instant queued = Instant.now().minusSeconds(600);
            ReportsMetadata saved = repo.save(populated(ReportsMetadata.class, x -> {
                x.setId(null);
                x.setOwnerTenantId(null);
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
            }));
            assertThat(repo.findById(saved.getId())).isPresent();
            assertThat(repo.findById(new org.bson.types.ObjectId().toHexString())).isEmpty();
            assertThat(repo.findById("not-an-object-id")).isEmpty();
            assertThat(repo.findRetryCandidates()).extracting(ReportsMetadata::getId).contains(saved.getId());
            assertThat(repo.findQueuedBetween(queued.minusSeconds(1), queued.plusSeconds(1))).hasSize(1);
            assertThat(repo.existsActiveInProgressByProductAndReportCode(product, "RC1")).isFalse();

            assertThat(repo.claimNextQueuedJob(10, c -> false)).isEmpty();
            ReportsMetadata claimed = repo.claimNextQueuedJob(100, c -> product.equals(c.getProductName())).orElseThrow();
            assertThat(claimed.getProcessingStatus()).isEqualTo(ProcessingStatus.IN_PROGRESS);
            assertThat(repo.existsActiveInProgressByProductAndReportCode(product, "RC1")).isTrue();
            assertThat(repo.countInProgressByFormat(ReportFormatEnum.CSV)).isGreaterThanOrEqualTo(1);

            repo.requeueInProgressById(saved.getId());
            assertThat(repo.findById(saved.getId()).orElseThrow().getProcessingStatus()).isEqualTo(ProcessingStatus.QUEUED);
            repo.claimNextQueuedJob(100, c -> product.equals(c.getProductName()));
            repo.requeueStaleInProgressJobs(Instant.now().plusSeconds(60));
            assertThat(repo.findById(saved.getId()).orElseThrow().getProcessingStatus()).isEqualTo(ProcessingStatus.QUEUED);

            ReportsMetadata again = repo.findById(saved.getId()).orElseThrow();
            again.setFailureReason("boom");
            assertThat(repo.update(again).getFailureReason()).isEqualTo("boom");
        });
        TenantContext.runAs(OTHER,
                () -> assertThat(repo.claimNextQueuedJob(100, c -> product.equals(c.getProductName()))).isEmpty());
    }

    @Test
    void merchantJobsBatchesAndLocks() {
        MerchantReportJobMongoRepositoryAdapter jobs = new MerchantReportJobMongoRepositoryAdapter(mongo);
        MerchantReportBatchMongoRepositoryAdapter batches = new MerchantReportBatchMongoRepositoryAdapter(mongo);
        ReportLockMongoRepositoryAdapter locks = new ReportLockMongoRepositoryAdapter(mongo);
        TenantContext.runAs(ORG, () -> {
            String batchId = unique("batch");
            jobs.insertAll(null);
            jobs.insertAll(List.of());
            jobs.insertAll(List.of(job(batchId, 100), job(batchId, 50)));
            assertThat(jobs.existsActiveByBatchId(batchId)).isTrue();
            MerchantReportJob first = jobs.claimNextQueuedJob().orElseThrow();
            MerchantReportJob second = jobs.claimNextQueuedJob().orElseThrow();
            assertThat(first.getAttemptCount()).isGreaterThanOrEqualTo(1);
            jobs.markCompleted(first.getId(), Instant.now(), 5L, null);
            jobs.markFailed(second.getId(), Instant.now(), 6L, "bad", Instant.now().plusSeconds(60));
            assertThat(jobs.existsFailedByBatchId(batchId)).isTrue();
            assertThat(jobs.existsActiveByBatchId(batchId)).isFalse();
            jobs.requeue(second.getId());
            assertThat(jobs.existsActiveByBatchId(batchId)).isTrue();
            jobs.claimNextQueuedJob();
            jobs.requeueStaleInProgressJobs(Instant.now().plusSeconds(10));
            assertThat(jobs.existsActiveByBatchId(batchId)).isTrue();
            assertThat(jobs.deleteByStatusAndCompletedAtBefore(ProcessingStatus.SUCCESS, Instant.now().plusSeconds(10)))
                    .isGreaterThanOrEqualTo(1);

            MerchantReportBatch batch = populated(MerchantReportBatch.class, x -> {
                x.setId(null);
                x.setOwnerTenantId(null);
                x.setStatus(ProcessingStatus.QUEUED);
                x.setSelectionType(MerchantSelectionType.ALL.name());
                x.setCreatedAt(Instant.now().minusSeconds(10));
                x.setRequest(null);
                x.setReportSpec(null);
            });
            batches.insert(batch);
            MerchantReportBatch claimed = batches.claimNextQueuedAllBatch().orElseThrow();
            assertThat(claimed.getStatus()).isEqualTo(ProcessingStatus.IN_PROGRESS);
            assertThat(batches.claimNextQueuedAllBatch()).isEmpty();
            assertThat(batches.findById(claimed.getId())).isPresent();
            assertThat(batches.existsByIdAndStatus(claimed.getId(), ProcessingStatus.IN_PROGRESS)).isTrue();
            batches.updateBatchProgress(claimed.getId(), "cur", 9, 3, ProcessingStatus.SUCCESS, Instant.now().minusSeconds(5),
                    Instant.now().plusSeconds(60));
            MerchantReportBatch updated = batches.findById(claimed.getId()).orElseThrow();
            assertThat(updated.getTotalMerchants()).isEqualTo(9);
            assertThat(updated.getStatus()).isEqualTo(ProcessingStatus.SUCCESS);
            batches.updateExpiresAtIfStatus(claimed.getId(), ProcessingStatus.SUCCESS, null);
            batches.updateExpiresAtIfStatus(claimed.getId(), ProcessingStatus.SUCCESS, Instant.now().plusSeconds(5));
            assertThat(batches.deleteByStatusAndBuildCompletedAtBefore(ProcessingStatus.SUCCESS, Instant.now()))
                    .isGreaterThanOrEqualTo(1);

            String key = unique("lock");
            assertThat(locks.tryAcquire(key, Duration.ofMinutes(5))).isTrue();
            assertThat(locks.tryAcquire(key, Duration.ofMinutes(5))).isFalse();
            locks.release(key);
            assertThat(locks.tryAcquire(key, Duration.ofMillis(-1))).isTrue();
            assertThat(locks.tryAcquire(key, Duration.ofMinutes(1))).isTrue();
        });
    }

    private static MerchantReportJob job(String batchId, int queuedAgoSeconds) {
        return populated(MerchantReportJob.class, x -> {
            x.setId(null);
            x.setOwnerTenantId(null);
            x.setBatchId(batchId);
            x.setStatus(ProcessingStatus.QUEUED);
            x.setQueuedAt(Instant.now().minusSeconds(queuedAgoSeconds));
        });
    }

    @Test
    void fileUploadMetadataNotificationsAndAudit() {
        FileUploadMetadataMongoRepositoryAdapter files = new FileUploadMetadataMongoRepositoryAdapter(template());
        NotificationMongoRepositoryAdapter notifications = new NotificationMongoRepositoryAdapter(template());
        AuditLogEntryMongoRepositoryAdapter audits = new AuditLogEntryMongoRepositoryAdapter(template());
        TenantContext.runAs(ORG, () -> {
            String product = unique("PROD");
            FileUploadMetadata saved = files.save(populated(FileUploadMetadata.class, x -> {
                x.setId(null);
                x.setProductName(product);
                x.setFileName("logo.png");
            }));
            assertThat(saved.getId()).isNotNull();
            assertThat(files.findByFileName("logo.png")).isPresent();
            assertThat(files.findByProductNameAndFileName(product, "logo.png")).isPresent();
            assertThat(files.findByProductName(product)).isPresent();
            assertThat(files.findAllByCommunicationChannelIn(List.of("none"))).isEmpty();

            String user = unique("user");
            Notification created = notifications.create(Notification.builder().userId(user).title("t").message("m")
                    .module("mod").type("INFO").read(false).createdAt(Instant.now()).build());
            assertThat(notifications.findUnreadByUserId(user)).hasSize(1);
            created.setRead(true);
            notifications.update(created);
            assertThat(notifications.findUnreadByUserId(user)).isEmpty();
            assertThat(notifications.findById(created.getId())).isPresent();

            AuditLogEntry entry = audits.save(populated(AuditLogEntry.class, x -> {
                x.setId(null);
                x.setOwnerTenantId(null);
            }));
            assertThat(audits.findById(entry.getId())).isPresent();
        });
    }

    @Test
    void customFieldReportsAndSystemConfigurationRepositories() {
        CustomFieldConfigMongoRepositoryAdapter custom = new CustomFieldConfigMongoRepositoryAdapter(template());
        CustomFieldConfigHistoryMongoRepositoryAdapter customHistory = new CustomFieldConfigHistoryMongoRepositoryAdapter(
                template());
        ReportsConfigurationMongoRepositoryAdapter reports = new ReportsConfigurationMongoRepositoryAdapter(template());
        ReportSpecHistoryMongoRepositoryAdapter specHistory = new ReportSpecHistoryMongoRepositoryAdapter(template());
        SystemConfigurationMongoRepositoryAdapter system = new SystemConfigurationMongoRepositoryAdapter(template());
        SystemConfigHistoryMongoRepositoryAdapter systemHistory = new SystemConfigHistoryMongoRepositoryAdapter(template());
        TempStorageMongoRepositoryAdapter temp = new TempStorageMongoRepositoryAdapter(template());
        TemplateConfigHistoryMongoRepositoryAdapter templateHistory = new TemplateConfigHistoryMongoRepositoryAdapter(
                template());
        TenantContext.runAs(ORG, () -> {
            String product = unique("PROD");
            CustomFieldConfig c = custom.save(populated(CustomFieldConfig.class, x -> {
                x.setId(null);
                x.setOwnerTenantId(null);
                x.setProductName(product);
                x.setIsDeleted(false);
                x.setIsLatest(true);
            }));
            assertThat(custom.findById(c.getId())).isPresent();
            assertThat(custom.findByProductName(product)).isPresent();
            assertThat(custom.findByIdActiveLatest(c.getId())).isPresent();
            assertThat(custom.findByProductNameActiveLatest(product)).isPresent();
            assertThat(custom.findAllActiveLatest()).extracting(CustomFieldConfig::getId).contains(c.getId());
            c.setIsLatest(false);
            custom.update(c);
            assertThat(custom.findByIdActiveLatest(c.getId())).isEmpty();
            assertThat(customHistory.save(populated(CustomFieldConfigHistory.class, x -> {
                x.setId(null);
                x.setOwnerTenantId(null);
            }))).isNotNull();

            ReportsConfiguration rc = reports.save(populated(ReportsConfiguration.class, x -> {
                x.setId(null);
                x.setOwnerTenantId(null);
                x.setProductName(product);
                x.setIsDeleted(false);
            }));
            assertThat(reports.findByIdNotDeleted(rc.getId())).isPresent();
            assertThat(reports.findByProductName(product)).isPresent();
            assertThat(reports.findByProductNameActive(product)).isPresent();
            assertThat(reports.findByReportCode("nothing")).isEmpty();
            assertThat(reports.findByProductNameAndReportCode(product, "nothing")).isEmpty();
            assertThat(reports.findByProductNameAndOutputFileName(product, "nothing")).isEmpty();
            assertThat(reports.findAllNotDeleted()).extracting(ReportsConfiguration::getId).contains(rc.getId());
            assertThat(reports.findAll()).isNotEmpty();
            rc.setIsDeleted(true);
            reports.update(rc);
            assertThat(reports.findByIdNotDeleted(rc.getId())).isEmpty();

            specHistory.save(populated(ReportSpecHistory.class, x -> {
                x.setReportCode("RC-H");
                x.setProductName(product);
                x.setVersion(7);
            }));
            assertThat(specHistory.findByReportCodeAndVersion("RC-H", 7)).isPresent();
            assertThat(specHistory.findByReportCodeAndProductNameAndVersion("RC-H", product, 7)).isPresent();

            String endpoint = unique("/endpoint");
            SystemConfiguration sc = system.save(populated(SystemConfiguration.class, x -> {
                x.setId(null);
                x.setOwnerTenantId(null);
                x.setProductName(product);
                x.setIsDeleted(false);
                x.setActive(true);
                x.setMerchantConfigEndpoint(endpoint);
            }));
            assertThat(system.findByProductName(product)).isPresent();
            assertThat(system.findById(sc.getId())).isPresent();
            assertThat(system.findByIdNotDeleted(sc.getId())).isPresent();
            assertThat(system.findByProductNameNotDeleted(product)).isPresent();
            assertThat(system.findAllNotDeleted()).extracting(SystemConfiguration::getId).contains(sc.getId());
            assertThat(system.findAllByProductNameNotDeleted(product)).hasSize(1);
            assertThat(system.findByMerchantConfigEndpointActiveNotDeleted(endpoint)).isPresent();
            assertThat(system.findAll()).isNotEmpty();
            sc.setActive(false);
            system.update(sc);
            assertThat(system.findByMerchantConfigEndpointActiveNotDeleted(endpoint)).isEmpty();

            systemHistory.save(populated(SystemConfigHistory.class, x -> {
                x.setId(null);
                x.setOwnerTenantId(null);
                x.setProductName(product);
                x.setVersion(2);
            }));
            assertThat(systemHistory.findByProductNameAndVersion(product, 2)).isPresent();

            TempStorage t = temp.save(populated(TempStorage.class, x -> {
                x.setId(null);
                x.setOwnerTenantId(null);
            }));
            assertThat(temp.findById(t.getId())).isPresent();

            String templateId = unique("tpl");
            templateHistory.save(populated(TemplateConfigHistory.class, x -> {
                x.setOwnerTenantId(null);
                x.setTemplateId(templateId);
                x.setVersion(4);
            }));
            assertThat(templateHistory.findByTemplateIdAndVersion(templateId, 4)).isPresent();
        });
    }

    @Test
    void reportsMongoTemplateHelpers() {
        ReportsMongoTemplate<SystemConfiguration> t = template();
        TenantContext.runAs(ORG, () -> {
            String product = unique("PROD");
            SystemConfiguration sc = t.createRecord(populated(SystemConfiguration.class, x -> {
                x.setId(null);
                x.setOwnerTenantId(null);
                x.setProductName(product);
            }));
            assertThat(t.findByProductName(product)).isNotNull();
            assertThat(t.findSystemConfigurationByProductName("none")).isNull();
            assertThat(t.findById(sc.getId(), SystemConfiguration.class)).isNotNull();
            assertThat(t.findAllRecords(SystemConfiguration.class)).isNotEmpty();
            assertThat(t.findOneWithCriteria(SystemConfiguration.class, Criteria.where("productName").is(product)))
                    .isNotNull();
            assertThat(t.findAllWithCriteria(SystemConfiguration.class, Criteria.where("productName").is(product)))
                    .hasSize(1);
            sc.setMerchantConfigEndpoint("/changed");
            assertThat(t.updateRecord(sc, SystemConfiguration.class).getMerchantConfigEndpoint()).isEqualTo("/changed");
            SystemConfiguration replacement = populated(SystemConfiguration.class, x -> {
                x.setId(sc.getId());
                x.setOwnerTenantId(null);
                x.setProductName(product);
                x.setMerchantConfigEndpoint("/replaced");
            });
            assertThat(t.updateTheEntity("productName", product, replacement)).isNotNull();
            assertThat(t.createRecords(null)).isEmpty();
            assertThat(t.createRecords(List.of())).isEmpty();
            List<SystemConfiguration> batch = t.createRecords(List.of(populated(SystemConfiguration.class, x -> {
                x.setId(null);
                x.setOwnerTenantId(null);
                x.setProductName(unique("B"));
            })));
            assertThat(batch).hasSize(1);
            assertThat(t.getCacheName(SystemConfiguration.class)).startsWith("SystemConfiguration");
            assertThat(t.getCacheName(sc)).startsWith("SystemConfiguration");
            assertThat(t.find(new Query(Criteria.where("productName").is(product)), SystemConfiguration.class)).hasSize(1);
            assertThat(t.count(new Query(), SystemConfiguration.class, ReportsConstants.C001SYSTEMCONFIGURATION))
                    .isGreaterThanOrEqualTo(1);
            assertThatThrownBy(() -> t.find(null, SystemConfiguration.class, "x"))
                    .isInstanceOf(IllegalArgumentException.class);
            t.deleteById(new Query(Criteria.where("productName").is(product)), sc.getId(), SystemConfiguration.class);
            assertThat(t.findByProductName(product)).isNull();
            t.clearAllCache(SystemConfiguration.class);
        });
    }

    @Test
    void tenantScopedTemplateScopesEveryOperationToTheSessionOrganization() {
        String product = unique("PROD");
        String coll = ReportsConstants.C001SYSTEMCONFIGURATION;
        SystemConfiguration saved = TenantContext.callAs(ORG, () -> mongo.save(populated(SystemConfiguration.class, x -> {
            x.setId(null);
            x.setOwnerTenantId(null);
            x.setProductName(product);
        })));
        assertThat(saved.getOwnerTenantId()).isEqualTo(ORG);
        Query byProduct = new Query(Criteria.where("productName").is(product));

        TenantContext.runAs(OTHER, () -> {
            assertThat(mongo.find(new Query(Criteria.where("productName").is(product)), SystemConfiguration.class)).isEmpty();
            assertThat(mongo.find(new Query(Criteria.where("productName").is(product)), SystemConfiguration.class, coll))
                    .isEmpty();
            assertThat(mongo.findOne(new Query(Criteria.where("productName").is(product)), SystemConfiguration.class))
                    .isNull();
            assertThat(mongo.findOne(new Query(Criteria.where("productName").is(product)), SystemConfiguration.class, coll))
                    .isNull();
            assertThat(mongo.findAll(SystemConfiguration.class)).extracting(SystemConfiguration::getProductName)
                    .doesNotContain(product);
            assertThat(mongo.findAll(SystemConfiguration.class, coll)).extracting(SystemConfiguration::getProductName)
                    .doesNotContain(product);
            assertThat(mongo.findById(saved.getId(), SystemConfiguration.class)).isNull();
            assertThat(mongo.findById(saved.getId(), SystemConfiguration.class, coll)).isNull();
            assertThat(mongo.exists(new Query(Criteria.where("productName").is(product)), SystemConfiguration.class))
                    .isFalse();
            assertThat(mongo.exists(new Query(Criteria.where("productName").is(product)), coll)).isFalse();
            assertThat(mongo.exists(new Query(Criteria.where("productName").is(product)), SystemConfiguration.class, coll))
                    .isFalse();
            assertThat(mongo.count(new Query(Criteria.where("productName").is(product)), SystemConfiguration.class))
                    .isZero();
            assertThat(mongo.count(new Query(Criteria.where("productName").is(product)), coll)).isZero();
            assertThat(mongo.count(new Query(Criteria.where("productName").is(product)), SystemConfiguration.class, coll))
                    .isZero();
            Update u = new Update().set("merchantConfigEndpoint", "/x");
            assertThat(mongo.updateFirst(new Query(Criteria.where("productName").is(product)), u,
                    SystemConfiguration.class).getModifiedCount()).isZero();
            assertThat(mongo.updateFirst(new Query(Criteria.where("productName").is(product)), u, coll)
                    .getModifiedCount()).isZero();
            assertThat(mongo.updateFirst(new Query(Criteria.where("productName").is(product)), u,
                    SystemConfiguration.class, coll).getModifiedCount()).isZero();
            assertThat(mongo.updateMulti(new Query(Criteria.where("productName").is(product)), u,
                    SystemConfiguration.class).getModifiedCount()).isZero();
            assertThat(mongo.updateMulti(new Query(Criteria.where("productName").is(product)), u, coll)
                    .getModifiedCount()).isZero();
            assertThat(mongo.updateMulti(new Query(Criteria.where("productName").is(product)), u,
                    SystemConfiguration.class, coll).getModifiedCount()).isZero();
            assertThat(mongo.remove(new Query(Criteria.where("productName").is(product)), SystemConfiguration.class)
                    .getDeletedCount()).isZero();
            assertThat(mongo.remove(new Query(Criteria.where("productName").is(product)), SystemConfiguration.class, coll)
                    .getDeletedCount()).isZero();
            assertThat(mongo.remove(new Query(Criteria.where("productName").is(product)), coll).getDeletedCount())
                    .isZero();
            assertThat(mongo.findAllAndRemove(new Query(Criteria.where("productName").is(product)),
                    SystemConfiguration.class)).isEmpty();
            assertThat(mongo.findAllAndRemove(new Query(Criteria.where("productName").is(product)), coll)).isEmpty();
            assertThat(mongo.findAllAndRemove(new Query(Criteria.where("productName").is(product)),
                    SystemConfiguration.class, coll)).isEmpty();
            assertThat(mongo.findAndRemove(new Query(Criteria.where("productName").is(product)),
                    SystemConfiguration.class)).isNull();
            assertThat(mongo.findAndRemove(new Query(Criteria.where("productName").is(product)),
                    SystemConfiguration.class, coll)).isNull();
            assertThat(mongo.findAndModify(new Query(Criteria.where("productName").is(product)), u,
                    SystemConfiguration.class)).isNull();
            assertThat(mongo.findAndModify(new Query(Criteria.where("productName").is(product)), u,
                    SystemConfiguration.class, coll)).isNull();
            assertThat(mongo.findAndModify(new Query(Criteria.where("productName").is(product)), u,
                    FindAndModifyOptions.options(), SystemConfiguration.class)).isNull();
            assertThat(mongo.findAndModify(new Query(Criteria.where("productName").is(product)), u,
                    FindAndModifyOptions.options(), SystemConfiguration.class, coll)).isNull();
            assertThatThrownBy(() -> mongo.remove(saved)).isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> mongo.remove(saved, coll)).isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> mongo.save(saved)).isInstanceOf(IllegalStateException.class);
        });

        TenantContext.runAs(ORG, () -> {
            Update set = new Update().set("merchantConfigEndpoint", "/mine");
            assertThat(mongo.updateFirst(byProduct, set, SystemConfiguration.class).getModifiedCount()).isEqualTo(1);
            assertThat(mongo.findAndModify(new Query(Criteria.where("productName").is(product)), set,
                    FindAndModifyOptions.options().returnNew(true), SystemConfiguration.class)).isNotNull();
            assertThat(mongo.upsert(new Query(Criteria.where("productName").is(unique("U"))), new Update()
                    .set("active", true), SystemConfiguration.class).getUpsertedId()).isNotNull();
            assertThat(mongo.upsert(new Query(Criteria.where("productName").is(unique("U"))), new Update()
                    .set("active", true), coll).getUpsertedId()).isNotNull();
            assertThat(mongo.upsert(new Query(Criteria.where("productName").is(unique("U"))), new Update()
                    .set("active", true), SystemConfiguration.class, coll).getUpsertedId()).isNotNull();
            assertThat(mongo.findAndReplace(new Query(Criteria.where("productName").is(product)),
                    populated(SystemConfiguration.class, x -> {
                        x.setId(saved.getId());
                        x.setOwnerTenantId(null);
                        x.setProductName(product);
                    }), FindAndReplaceOptions.options().returnNew(), SystemConfiguration.class, coll,
                    SystemConfiguration.class)).isNotNull();
            assertThat(mongo.insert(populated(SystemConfiguration.class, x -> {
                x.setId(null);
                x.setOwnerTenantId(null);
                x.setProductName(unique("I"));
            })).getOwnerTenantId()).isEqualTo(ORG);
            assertThat(mongo.insert(List.of(populated(SystemConfiguration.class, x -> {
                x.setId(null);
                x.setOwnerTenantId(null);
                x.setProductName(unique("I"));
            })), SystemConfiguration.class)).hasSize(1);
            assertThat(mongo.insert(List.of(populated(SystemConfiguration.class, x -> {
                x.setId(null);
                x.setOwnerTenantId(null);
                x.setProductName(unique("I"));
            })), coll)).hasSize(1);
            assertThat(mongo.insert(populated(SystemConfiguration.class, x -> {
                x.setId(null);
                x.setOwnerTenantId(null);
                x.setProductName(unique("I"));
            }), coll).getOwnerTenantId()).isEqualTo(ORG);
            assertThat(mongo.insertAll(List.of(populated(SystemConfiguration.class, x -> {
                x.setId(null);
                x.setOwnerTenantId(null);
                x.setProductName(unique("I"));
            })))).hasSize(1);
            assertThat(mongo.save(populated(SystemConfiguration.class, x -> {
                x.setId(null);
                x.setOwnerTenantId(null);
                x.setProductName(unique("S"));
            }), coll).getOwnerTenantId()).isEqualTo(ORG);
            assertThatThrownBy(() -> mongo.upsert(byProduct, org.springframework.data.mongodb.core.aggregation.AggregationUpdate.update(),
                    SystemConfiguration.class)).isInstanceOf(UnsupportedOperationException.class);
            assertThatThrownBy(() -> mongo.aggregate(
                    org.springframework.data.mongodb.core.aggregation.Aggregation.newAggregation(
                            org.springframework.data.mongodb.core.aggregation.Aggregation.limit(1)),
                    SystemConfiguration.class, Document.class)).isInstanceOf(UnsupportedOperationException.class);
            assertThatThrownBy(() -> mongo.aggregate(
                    org.springframework.data.mongodb.core.aggregation.Aggregation.newAggregation(
                            org.springframework.data.mongodb.core.aggregation.Aggregation.limit(1)),
                    coll, Document.class)).isInstanceOf(UnsupportedOperationException.class);
            Query foreign = new Query(Criteria.where("ownerTenantId").is(OTHER));
            assertThatThrownBy(() -> mongo.find(foreign, SystemConfiguration.class))
                    .isInstanceOf(IllegalStateException.class);
            assertThat(mongo.remove(saved).getDeletedCount()).isEqualTo(1);
        });
    }
}
