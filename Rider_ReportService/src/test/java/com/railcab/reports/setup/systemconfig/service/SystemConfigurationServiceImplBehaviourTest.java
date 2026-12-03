package com.railcab.reports.setup.systemconfig.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockMultipartFile;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.archival.dto.ArchivalCorrectionRequest;
import com.railcab.reports.archival.dto.ArchivalRetrieveResponse;
import com.railcab.reports.archival.model.ArchivalTier;
import com.railcab.reports.archival.service.ArchivalCorrectionService;
import com.railcab.reports.archival.service.ArchivalLookupService;
import com.railcab.reports.archival.service.ArchivalRetrievalService;
import com.railcab.reports.constants.EnumHelper.MailProvidersEnum;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.SaveAction;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;
import com.railcab.reports.datasources.exception.ProviderMappingException;
import com.railcab.reports.datasources.exception.UnsupportedProviderException;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.exceptions.DataNotFoundException;
import com.railcab.reports.exceptions.DuplicateConfigException;
import com.railcab.reports.exceptions.ResourceNotFoundException;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.execution.ReportRedisService;
import com.railcab.reports.generation.storage.exception.StorageValidationException;
import com.railcab.reports.generation.storage.file.FileStorageService;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.generation.storage.s3.S3Service;
import com.railcab.reports.notification.exception.MailValidationException;
import com.railcab.reports.notification.model.MailConfig;
import com.railcab.reports.security.exception.InvalidEncryptedPayloadException;
import com.railcab.reports.security.exception.MissingEncryptionIndexException;
import com.railcab.reports.security.exception.ResponseEncryptionException;
import com.railcab.reports.setup.customfield.dto.CustomFieldConfigData;
import com.railcab.reports.setup.customfield.dto.CustomFieldExcelUploadResponse;
import com.railcab.reports.setup.customfield.dto.ExcelParseError;
import com.railcab.reports.setup.customfield.dto.ExcelParseResult;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.customfield.repository.CustomFieldConfigHistoryRepository;
import com.railcab.reports.setup.customfield.repository.CustomFieldConfigRepository;
import com.railcab.reports.setup.customfield.service.CustomFieldConfigServiceHelperImpl;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.repository.ReportsConfigurationRepository;
import com.railcab.reports.setup.systemconfig.dto.ProductInfoDTO;
import com.railcab.reports.setup.systemconfig.exception.SystemConfigurationDeleteException;
import com.railcab.reports.setup.systemconfig.exception.SystemConfigurationRollbackException;
import com.railcab.reports.setup.systemconfig.model.SystemConfigHistory;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.systemconfig.repository.SystemConfigurationRepository;
import com.railcab.reports.testsupport.TestAuth;
import com.railcab.reports.util.security.AESUtil;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SystemConfigurationServiceImplBehaviourTest {

    @Mock
    private SystemConfigurationRepository repository;
    @Mock
    private SystemConfigurationHistoryHelper historyHelper;
    @Mock
    private ReportsConfigurationRepository reportsConfigurationRepository;
    @Mock
    private SystemConfigurationHelperServiceImpl helper;
    @Mock
    private CustomFieldConfigRepository customFieldRepository;
    @Mock
    private FileStorageService fileStorageService;
    @Mock
    private CustomFieldConfigServiceHelperImpl customFieldHelper;
    @Mock
    private CustomFieldConfigHistoryRepository customFieldHistoryRepository;
    @Mock
    private AESUtil aesUtil;
    @Mock
    private S3Service s3Service;
    @Mock
    private ReportRedisService redis;
    @Mock
    private ArchivalLookupService archivalLookup;
    @Mock
    private ArchivalRetrievalService archivalRetrieval;
    @Mock
    private ArchivalCorrectionService archivalCorrection;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private SystemConfigurationServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new SystemConfigurationServiceImpl(repository, historyHelper, objectMapper,
                reportsConfigurationRepository, helper, customFieldRepository, fileStorageService, customFieldHelper,
                customFieldHistoryRepository, aesUtil, s3Service, redis, archivalLookup, archivalRetrieval,
                archivalCorrection);
        service.initializeProviderRegistries();
        TestAuth.login("admin-1", "org-a");
        when(repository.save(any(SystemConfiguration.class))).thenAnswer(i -> {
            SystemConfiguration c = i.getArgument(0);
            if (c.getId() == null) {
                c.setId("generated-id");
            }
            return c;
        });
        when(repository.update(any(SystemConfiguration.class))).thenAnswer(i -> i.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        TestAuth.clear();
    }

    private static SystemConfiguration config(String product, int steps) {
        SystemConfiguration c = new SystemConfiguration();
        c.setProductName(product);
        c.setStepsCompleted(steps);
        return c;
    }

    private static SystemConfiguration existing(String id, String product, boolean active, boolean deleted, int steps) {
        SystemConfiguration e = config(product, steps);
        e.setId(id);
        e.setActive(active);
        e.setIsDeleted(deleted);
        e.setVersion(3);
        return e;
    }

    // ---------------------------------------------------------------- createOrUpdate

    @Test
    void firstSaveAlwaysBecomesADraftEvenWhenFinalSubmitIsAsked() {
        SystemConfiguration incoming = config("RIDES", 4);
        incoming.setReportFormat(List.of(ReportFormatEnum.CSV));
        when(repository.findByProductName("RIDES")).thenReturn(Optional.empty());

        SystemConfiguration created = service.createOrUpdateSystemConfiguration(incoming, SaveAction.FINAL_SUBMIT, "idx");

        assertThat(created.getActive()).isFalse();
        assertThat(created.getCreatedBy()).isEqualTo("admin-1");
        assertThat(created.getIsDeleted()).isFalse();
        assertThat(created.getVersion()).isNotNull();
        verify(helper).applyTemplateDefaults(eq(incoming), eq(SaveAction.AUTO_SAVE));
        verify(redis).create(anyString(), eq(created), eq("generated-id"));
    }

    @Test
    void anAutoSaveWithoutFormatsSkipsTemplateDefaultsAndSurvivesARedisOutage() {
        SystemConfiguration incoming = config("RIDES", 1);
        when(repository.findByProductName("RIDES")).thenReturn(Optional.empty());
        doThrow(new DataAccessResourceFailureException("redis down")).when(redis).create(anyString(), any(), anyString());

        SystemConfiguration created = service.createOrUpdateSystemConfiguration(incoming, SaveAction.AUTO_SAVE, null);

        assertThat(created).isSameAs(incoming);
        verify(helper, never()).applyTemplateDefaults(any(), any());
    }

    @Test
    void finalSubmitBeforeTheLastStepIsDowngradedToAutoSave() {
        SystemConfiguration incoming = config("RIDES", 2);
        when(repository.findByProductName("RIDES")).thenReturn(Optional.empty());

        SystemConfiguration created = service.createOrUpdateSystemConfiguration(incoming, SaveAction.FINAL_SUBMIT, "idx");

        assertThat(created.getActive()).isFalse();
    }

    @Test
    void anAutoSaveOverAnExistingDraftKeepsItsIdentityAndStaysInactive() {
        SystemConfiguration current = existing("id-1", "RIDES", false, false, 2);
        when(repository.findByProductName("RIDES")).thenReturn(Optional.of(current));
        SystemConfiguration incoming = config("RIDES", 3);

        SystemConfiguration updated = service.createOrUpdateSystemConfiguration(incoming, SaveAction.AUTO_SAVE, null);

        assertThat(updated.getId()).isEqualTo("id-1");
        assertThat(updated.getVersion()).isEqualTo(3);
        assertThat(updated.getActive()).isFalse();
        assertThat(updated.getCreatedBy()).isEqualTo("admin-1");
        verify(helper).mergeMissingFields(current, incoming);
        verify(redis).update(anyString(), eq(updated), eq("id-1"));
    }

    @Test
    void finalSubmitOverAnExistingDraftDecryptsActivatesAndReturnsTheDecryptedCopy() throws Exception {
        SystemConfiguration current = existing("id-1", "RIDES", false, false, 4);
        when(repository.findByProductName("RIDES")).thenReturn(Optional.of(current));
        SystemConfiguration incoming = config("RIDES", 4);
        incoming.setDescription("encrypted-desc");

        SystemConfiguration returned = service.createOrUpdateSystemConfiguration(incoming, SaveAction.FINAL_SUBMIT, "idx");

        verify(helper).decryptSensitiveFields(incoming, "idx");
        verify(helper).applyTemplateDefaults(incoming, SaveAction.FINAL_SUBMIT);
        assertThat(incoming.getActive()).isTrue();
        assertThat(returned).isNotSameAs(incoming);
        assertThat(returned.getDescription()).isEqualTo("encrypted-desc");
    }

    @Test
    void finalSubmitRequiresTheEncryptionIndexWhenUpdating() {
        SystemConfiguration current = existing("id-1", "RIDES", false, false, 4);
        when(repository.findByProductName("RIDES")).thenReturn(Optional.of(current));

        assertThatThrownBy(() -> service.createOrUpdateSystemConfiguration(config("RIDES", 4), SaveAction.FINAL_SUBMIT, " "))
                .isInstanceOf(jakarta.validation.ValidationException.class);
    }

    @Test
    void finalSubmitRejectsASecondFinalConfigurationForTheSameProduct() {
        SystemConfiguration current = existing("id-1", "RIDES", true, false, 4);
        when(repository.findByProductName("RIDES")).thenReturn(Optional.of(current));
        SystemConfiguration incoming = config("RIDES", 4);
        incoming.setId("another-id");

        assertThatThrownBy(() -> service.createOrUpdateSystemConfiguration(incoming, SaveAction.FINAL_SUBMIT, "idx"))
                .isInstanceOf(DuplicateConfigException.class);
    }

    @Test
    void decryptionFailuresOnFinalSubmitMapToTypedErrors() throws Exception {
        SystemConfiguration current = existing("id-1", "RIDES", false, false, 4);
        when(repository.findByProductName("RIDES")).thenReturn(Optional.of(current));

        org.mockito.Mockito.doThrow(new IllegalArgumentException("bad")).when(helper)
                .decryptSensitiveFields(any(), anyString());
        assertThatThrownBy(() -> service.createOrUpdateSystemConfiguration(config("RIDES", 4), SaveAction.FINAL_SUBMIT, "idx"))
                .isInstanceOf(jakarta.validation.ValidationException.class);

        org.mockito.Mockito.doThrow(new SecurityException("mismatch")).when(helper)
                .decryptSensitiveFields(any(), anyString());
        assertThatThrownBy(() -> service.createOrUpdateSystemConfiguration(config("RIDES", 4), SaveAction.FINAL_SUBMIT, "idx"))
                .isInstanceOf(jakarta.validation.ValidationException.class);

        org.mockito.Mockito.doThrow(new IllegalStateException("boom")).when(helper)
                .decryptSensitiveFields(any(), anyString());
        assertThatThrownBy(() -> service.createOrUpdateSystemConfiguration(config("RIDES", 4), SaveAction.FINAL_SUBMIT, "idx"))
                .isInstanceOf(ServiceOperationException.class);
    }

    @Test
    void recreatingOverASoftDeletedConfigurationRequiresTheEncryptionIndexForFinalSubmit() {
        SystemConfiguration deleted = existing("id-1", "RIDES", false, true, 4);
        when(repository.findByProductName("RIDES")).thenReturn(Optional.of(deleted));

        assertThatThrownBy(() -> service.createOrUpdateSystemConfiguration(config("RIDES", 4), SaveAction.FINAL_SUBMIT, null))
                .isInstanceOf(MissingEncryptionIndexException.class);
    }

    @Test
    void recreatingOverASoftDeletedConfigurationReportsUndecryptablePayloads() throws Exception {
        SystemConfiguration deleted = existing("id-1", "RIDES", false, true, 4);
        when(repository.findByProductName("RIDES")).thenReturn(Optional.of(deleted));
        doThrow(new IllegalStateException("expired")).when(helper).decryptSensitiveFields(any(), anyString());
        SystemConfiguration incoming = config("RIDES", 4);
        incoming.setReportFormat(List.of(ReportFormatEnum.XLSX));

        assertThatThrownBy(() -> service.createOrUpdateSystemConfiguration(incoming, SaveAction.FINAL_SUBMIT, "idx"))
                .isInstanceOf(InvalidEncryptedPayloadException.class);
    }

    @Test
    void writesRequireASignedInUser() {
        TestAuth.clear();
        assertThatThrownBy(() -> service.createOrUpdateSystemConfiguration(config("RIDES", 1), SaveAction.AUTO_SAVE, null))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.update("id", config("RIDES", 1), SaveAction.AUTO_SAVE, null))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.deleteConfigById("id")).isInstanceOf(IllegalStateException.class);
    }

    // ---------------------------------------------------------------- update

    @Test
    void updateOfAnUnknownIdFailsWhenNothingIsArchived() {
        when(repository.findById("missing")).thenReturn(Optional.empty());
        when(archivalRetrieval.retrieveById(anyString(), eq("missing"))).thenReturn(null);

        assertThatThrownBy(() -> service.update("missing", config("RIDES", 1), SaveAction.AUTO_SAVE, null))
                .isInstanceOf(ResourceNotFoundException.class);

        ArchivalRetrieveResponse notFound = ArchivalRetrieveResponse.builder().tier(ArchivalTier.NOT_FOUND).build();
        when(archivalRetrieval.retrieveById(anyString(), eq("missing"))).thenReturn(notFound);
        assertThatThrownBy(() -> service.update("missing", config("RIDES", 1), SaveAction.AUTO_SAVE, null))
                .isInstanceOf(ResourceNotFoundException.class);

        ArchivalRetrieveResponse hot = ArchivalRetrieveResponse.builder().tier(ArchivalTier.HOT).build();
        when(archivalRetrieval.retrieveById(anyString(), eq("missing"))).thenReturn(hot);
        assertThatThrownBy(() -> service.update("missing", config("RIDES", 1), SaveAction.AUTO_SAVE, null))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateOfAnArchivedConfigurationCreatesACorrectionInsteadOfFailing() {
        when(repository.findById("old")).thenReturn(Optional.empty());
        ArchivalRetrieveResponse archived = ArchivalRetrieveResponse.builder().tier(ArchivalTier.COLD).build();
        when(archivalRetrieval.retrieveById(anyString(), eq("old"))).thenReturn(archived);
        SystemConfiguration corrected = config("RIDES", 4);
        when(archivalLookup.findByIdWithFallback(anyString(), eq("old"), eq(SystemConfiguration.class)))
                .thenReturn(corrected);
        SystemConfiguration changes = new SystemConfiguration();
        changes.setDescription("fixed typo");

        SystemConfiguration result = service.update("old", changes, SaveAction.AUTO_SAVE, null);

        assertThat(result).isSameAs(corrected);
        ArgumentCaptor<ArchivalCorrectionRequest> request = ArgumentCaptor.forClass(ArchivalCorrectionRequest.class);
        verify(archivalCorrection).createCorrection(request.capture(), eq("admin-1"));
        assertThat(request.getValue().getCorrectedFields()).containsEntry("description", "fixed typo")
                .doesNotContainKey("id");
        assertThat(request.getValue().getId()).isEqualTo("old");
    }

    @Test
    void updateOfAnArchivedConfigurationWithOnlyDefaultFieldsStillRecordsACorrection() {
        when(repository.findById("old")).thenReturn(Optional.empty());
        ArchivalRetrieveResponse archived = ArchivalRetrieveResponse.builder().tier(ArchivalTier.WARM).build();
        when(archivalRetrieval.retrieveById(anyString(), eq("old"))).thenReturn(archived);
        SystemConfiguration restored = config("RIDES", 1);
        when(archivalLookup.findByIdWithFallback(anyString(), eq("old"), eq(SystemConfiguration.class)))
                .thenReturn(restored);
        SystemConfiguration onlyDefaults = new SystemConfiguration();
        onlyDefaults.setCollectionsFieldMetadataLoaded(false);

        // primitive and defaulted fields are always serialised, so the correction map is never empty for a bean
        SystemConfiguration result = service.update("old", onlyDefaults, SaveAction.AUTO_SAVE, null);
        assertThat(result).isSameAs(restored);
        verify(archivalCorrection).createCorrection(any(), anyString());
    }

    @Test
    void updateWithAMeaningfulChangeArchivesHistoryAndBumpsTheVersion() {
        SystemConfiguration current = existing("id-1", "RIDES", true, false, 4);
        when(repository.findById("id-1")).thenReturn(Optional.of(current));
        when(helper.hasMeaningfulChanges(any(), any())).thenReturn(true);
        SystemConfiguration changes = config("RIDES", 4);
        changes.setReportFormat(List.of(ReportFormatEnum.PDF));

        SystemConfiguration updated = service.update("id-1", changes, SaveAction.AUTO_SAVE, null);

        verify(historyHelper).saveHistory(eq(current), anyString());
        assertThat(updated.getVersion()).isEqualTo(4);
        assertThat(updated.getUpdatedBy()).isEqualTo("admin-1");
        assertThat(updated.getId()).isEqualTo("id-1");
        assertThat(updated.getIsDeleted()).isFalse();
        verify(helper).applyTemplateDefaults(changes, SaveAction.AUTO_SAVE);
        verify(redis).update(anyString(), eq(updated), eq("id-1"));
    }

    @Test
    void updateWithoutChangesKeepsTheVersionAndAppliesDefaultsTwiceWhenFormatsAreMissing() {
        SystemConfiguration current = existing("id-1", "RIDES", true, false, 4);
        when(repository.findById("id-1")).thenReturn(Optional.of(current));
        when(helper.hasMeaningfulChanges(any(), any())).thenReturn(false);
        doThrow(new IllegalStateException("redis")).when(redis).update(anyString(), any(), anyString());

        SystemConfiguration updated = service.update("id-1", config("RIDES", 4), SaveAction.AUTO_SAVE, null);

        assertThat(updated.getVersion()).isEqualTo(3);
        verify(historyHelper, never()).saveHistory(any(), anyString());
        verify(helper, org.mockito.Mockito.times(2)).applyTemplateDefaults(any(), eq(SaveAction.AUTO_SAVE));
    }

    @Test
    void updateWithFinalSubmitNeedsAnIndexAndFailsOnUndecryptablePayloads() throws Exception {
        SystemConfiguration current = existing("id-1", "RIDES", true, false, 4);
        when(repository.findById("id-1")).thenReturn(Optional.of(current));

        assertThatThrownBy(() -> service.update("id-1", config("RIDES", 4), SaveAction.FINAL_SUBMIT, ""))
                .isInstanceOf(MissingEncryptionIndexException.class);

        doThrow(new IllegalStateException("expired")).when(helper).decryptSensitiveFields(any(), anyString());
        assertThatThrownBy(() -> service.update("id-1", config("RIDES", 4), SaveAction.FINAL_SUBMIT, "idx"))
                .isInstanceOf(InvalidEncryptedPayloadException.class);
    }

    @Test
    void updateWithFinalSubmitReturnsTheDecryptedCopy() {
        SystemConfiguration current = existing("id-1", "RIDES", true, false, 4);
        when(repository.findById("id-1")).thenReturn(Optional.of(current));
        when(helper.hasMeaningfulChanges(any(), any())).thenReturn(false);
        SystemConfiguration changes = config("RIDES", 4);
        changes.setDescription("d");
        changes.setReportFormat(List.of(ReportFormatEnum.CSV));

        SystemConfiguration returned = service.update("id-1", changes, SaveAction.FINAL_SUBMIT, "idx");

        assertThat(returned).isNotSameAs(changes);
        assertThat(returned.getDescription()).isEqualTo("d");
    }

    // ---------------------------------------------------------------- reads

    @Test
    void getAllPagesTheNonDeletedConfigurationsAndFailsWhenThereAreNone() {
        when(repository.findAllNotDeleted()).thenReturn(List.of());
        assertThatThrownBy(() -> service.getAll(PageRequest.of(0, 2))).isInstanceOf(DataNotFoundException.class);

        when(repository.findAllNotDeleted())
                .thenReturn(List.of(config("A", 1), config("B", 1), config("C", 1)));
        Page<SystemConfiguration> page = service.getAll(PageRequest.of(1, 2));
        assertThat(page.getContent()).extracting(SystemConfiguration::getProductName).containsExactly("C");
        assertThat(page.getTotalElements()).isEqualTo(3);
    }

    @Test
    void getByIdPrefersTheCacheAndEncryptsTheResponse() throws Exception {
        SystemConfiguration cached = existing("id-1", "RIDES", true, false, 4);
        when(redis.getById(anyString(), eq("id-1"), eq(SystemConfiguration.class))).thenReturn(cached);

        Optional<SystemConfiguration> found = service.getById("id-1", "idx");

        assertThat(found).containsSame(cached);
        verify(helper).encryptSensitiveFields(cached, "idx");
        verify(repository, never()).findByIdNotDeleted(anyString());
    }

    @Test
    void getByIdFallsBackToTheDatabaseThenToTheArchiveAndWarmsTheCache() {
        when(redis.getById(anyString(), eq("id-1"), eq(SystemConfiguration.class)))
                .thenThrow(new IllegalStateException("redis down"));
        SystemConfiguration fromDb = existing("id-1", "RIDES", true, false, 4);
        when(repository.findByIdNotDeleted("id-1")).thenReturn(Optional.of(fromDb));

        assertThat(service.getById("id-1", "idx")).containsSame(fromDb);
        verify(redis).create(anyString(), eq(fromDb), eq("id-1"));

        when(repository.findByIdNotDeleted("id-2")).thenReturn(Optional.empty());
        SystemConfiguration archived = existing("id-2", "RIDES", true, false, 4);
        when(archivalLookup.findByIdWithFallback(anyString(), eq("id-2"), eq(SystemConfiguration.class)))
                .thenReturn(archived);
        doThrow(new IllegalStateException("redis down")).when(redis).create(anyString(), eq(archived), anyString());
        assertThat(service.getById("id-2", "idx")).containsSame(archived);
    }

    @Test
    void getByIdFailsWhenNothingIsFoundAnywhere() {
        when(repository.findByIdNotDeleted("nope")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getById("nope", "idx")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getByIdMapsEncryptionProblemsToResponseEncryptionErrors() throws Exception {
        SystemConfiguration cached = existing("id-1", "RIDES", true, false, 4);
        when(redis.getById(anyString(), eq("id-1"), eq(SystemConfiguration.class))).thenReturn(cached);
        doThrow(new IllegalArgumentException("bad index")).when(helper).encryptSensitiveFields(any(), anyString());
        assertThatThrownBy(() -> service.getById("id-1", "idx")).isInstanceOf(ResponseEncryptionException.class);

        doThrow(new IllegalStateException("boom")).when(helper).encryptSensitiveFields(any(), anyString());
        assertThatThrownBy(() -> service.getById("id-1", "idx")).isInstanceOf(ResponseEncryptionException.class);
    }

    @Test
    void getByIdWithoutEncryptionReturnsNullWhenUnknownAndCachesWhatItFinds() {
        when(redis.getById(anyString(), eq("cached"), eq(SystemConfiguration.class)))
                .thenReturn(existing("cached", "RIDES", true, false, 4));
        assertThat(service.getById("cached")).isNotNull();

        when(redis.getById(anyString(), eq("id-1"), eq(SystemConfiguration.class)))
                .thenThrow(new IllegalStateException("down"));
        when(repository.findByIdNotDeleted("id-1")).thenReturn(Optional.of(existing("id-1", "RIDES", true, false, 4)));
        assertThat(service.getById("id-1")).isNotNull();
        verify(redis).create(anyString(), any(), eq("id-1"));

        when(repository.findByIdNotDeleted("none")).thenReturn(Optional.empty());
        assertThat(service.getById("none")).isNull();

        when(repository.findByIdNotDeleted("warm-fail")).thenReturn(Optional.of(existing("warm-fail", "R", true, false, 1)));
        doThrow(new IllegalStateException("down")).when(redis).create(anyString(), any(), eq("warm-fail"));
        assertThat(service.getById("warm-fail")).isNotNull();
    }

    @Test
    void getByModuleNameAndFetchByProductNameUseTheNonDeletedLookup() {
        SystemConfiguration c = config("RIDES", 1);
        when(repository.findByProductNameNotDeleted("RIDES")).thenReturn(Optional.of(c));
        assertThat(service.getByModuleName("RIDES")).containsSame(c);
        assertThat(service.fetchByProductName(" RIDES ")).isSameAs(c);

        assertThatThrownBy(() -> service.fetchByProductName(" ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.fetchByProductName(null)).isInstanceOf(IllegalArgumentException.class);
        when(repository.findByProductNameNotDeleted("OTHER")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.fetchByProductName("OTHER")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void productNameListsAreFilteredAndDeduplicated() {
        SystemConfiguration a = config("A", 1);
        a.setDescription("first");
        SystemConfiguration a2 = config("A", 1);
        a2.setDescription("first");
        SystemConfiguration b = config("B", 1);
        SystemConfiguration blank = config(" ", 1);
        when(repository.findAllNotDeleted()).thenReturn(List.of(a, a2, b, blank));

        assertThat(service.getAllProductNames()).containsExactly(new ProductInfoDTO("A", "first"),
                new ProductInfoDTO("B", null));

        ReportsConfiguration configuredB = new ReportsConfiguration();
        configuredB.setProductName("B");
        configuredB.setIsDeleted(false);
        ReportsConfiguration deletedA = new ReportsConfiguration();
        deletedA.setProductName("A");
        deletedA.setIsDeleted(true);
        when(reportsConfigurationRepository.findAll()).thenReturn(List.of(configuredB, deletedA));
        assertThat(service.getAllFilteredProductNames()).containsExactly(new ProductInfoDTO("A", "first"));

        when(reportsConfigurationRepository.findAll()).thenReturn(List.of());
        assertThat(service.getAllFilteredProductNames()).hasSize(2);

        when(repository.findAllNotDeleted()).thenReturn(List.of());
        assertThat(service.getAllProductNames()).isEmpty();
        assertThat(service.getAllFilteredProductNames()).isEmpty();
    }

    @Test
    void channelsComeFromTheStoredConfiguration() {
        SystemConfiguration c = config("RIDES", 1);
        c.setStorageProvider(List.of(StorageCategoryEnum.SFTP, StorageCategoryEnum.CLOUD));
        when(repository.findByProductName("RIDES")).thenReturn(Optional.of(c));
        when(repository.findByProductName("NONE")).thenReturn(Optional.empty());

        assertThat(service.fetchStorageChannels("RIDES")).containsExactly("SFTP", "CLOUD");
        assertThat(service.fetchStorageChannels("NONE")).isEmpty();
        assertThat(service.fetchDeliveryChannels("RIDES")).isEmpty();
        assertThat(service.fetchDeliveryChannels("NONE")).isEmpty();
        c.setStorageProvider(List.of());
        assertThat(service.fetchStorageChannels("RIDES")).isEmpty();
    }

    // ---------------------------------------------------------------- delete

    @Test
    void deleteSoftDeletesRecordsTheActorAndEvictsTheCache() {
        SystemConfiguration current = existing("id-1", "RIDES", true, false, 4);
        when(repository.findById("id-1")).thenReturn(Optional.of(current));

        SystemConfiguration deleted = service.deleteConfigById("id-1");

        assertThat(deleted.getIsDeleted()).isTrue();
        assertThat(deleted.getActive()).isFalse();
        assertThat(deleted.getDeletedBy()).isEqualTo("admin-1");
        assertThat(deleted.getDeletedAt()).isNotNull();
        verify(redis).delete(anyString(), eq("id-1"), eq(SystemConfiguration.class));

        doThrow(new IllegalStateException("down")).when(redis).delete(anyString(), anyString(), any());
        current.setIsDeleted(false);
        assertThat(service.deleteConfigById("id-1")).isNotNull();
    }

    @Test
    void deleteWrapsMissingAndAlreadyDeletedConfigurations() {
        when(repository.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.deleteConfigById("missing")).isInstanceOf(SystemConfigurationDeleteException.class)
                .hasCauseInstanceOf(ResourceNotFoundException.class);

        when(repository.findById("gone")).thenReturn(Optional.of(existing("gone", "R", false, true, 1)));
        assertThatThrownBy(() -> service.deleteConfigById("gone")).isInstanceOf(SystemConfigurationDeleteException.class);
    }

    // ---------------------------------------------------------------- providers

    @Test
    void mapToProviderClassBuildsTheRightTypeAndRejectsBadInput() {
        Map<String, Object> storage = Map.of("sftpHost", "h", "sftpPort", 22);
        assertThat(service.mapToProviderClass("sftp", objectMapper, storage)).isInstanceOf(FileStorageInfo.class);
        assertThat(service.mapToProviderClass("CLOUD", objectMapper, storage)).isInstanceOf(FileStorageInfo.class);
        Map<String, Object> mail = Map.of("host", "h", "port", 25);
        assertThat(service.mapToProviderClass("SMTP", objectMapper, mail)).isInstanceOf(MailConfig.class);
        assertThat(service.mapToProviderClass(" mailgun ", objectMapper, mail)).isInstanceOf(MailConfig.class);

        assertThatThrownBy(() -> service.mapToProviderClass(" ", objectMapper, mail))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.mapToProviderClass("FTP", objectMapper, mail))
                .isInstanceOf(UnsupportedProviderException.class);
        assertThatThrownBy(() -> service.mapToProviderClass("SFTP", objectMapper, "not-an-object"))
                .isInstanceOf(ProviderMappingException.class);
    }

    @Test
    void validateStorageDispatchesToTheProviderValidatorAndTranslatesFailures() {
        assertThat(service.validateStorage(null).getStatusCode()).isEqualTo(400);
        assertThat(service.validateStorage(new FileStorageInfo()).getStatusCode()).isEqualTo(400);

        FileStorageInfo mount = new FileStorageInfo();
        mount.setProvider(StorageCategoryEnum.MOUNT);
        assertThat(service.validateStorage(mount).getStatusCode()).isEqualTo(400);

        FileStorageInfo sftp = new FileStorageInfo();
        sftp.setProvider(StorageCategoryEnum.SFTP);
        sftp.setSftpHost("h");
        CommonResponseObject ok = service.validateStorage(sftp);
        assertThat(ok.isSuccess()).isTrue();
        assertThat((Map<String, Object>) ok.getResponseObject()).containsEntry("connectionActive", true);
        verify(helper).validateSftp(sftp);

        doThrow(new StorageValidationException("cannot connect")).when(helper).validateSftp(sftp);
        CommonResponseObject rejected = service.validateStorage(sftp);
        assertThat(rejected.getStatusCode()).isEqualTo(422);
        assertThat(rejected.getMessage()).isEqualTo("cannot connect");

        doThrow(new IllegalStateException("boom")).when(helper).validateSftp(sftp);
        assertThat(service.validateStorage(sftp).getStatusCode()).isEqualTo(500);

        FileStorageInfo cloud = new FileStorageInfo();
        cloud.setProvider(StorageCategoryEnum.CLOUD);
        assertThat(service.validateStorage(cloud).isSuccess()).isTrue();
        verify(helper).validateCloud(cloud);
    }

    @Test
    void validateMailDispatchesByProvider() {
        assertThatThrownBy(() -> service.validateMail(null)).isInstanceOf(MailValidationException.class);
        assertThatThrownBy(() -> service.validateMail(new MailConfig())).isInstanceOf(MailValidationException.class);

        MailConfig cloud = new MailConfig();
        cloud.setProvider(MailProvidersEnum.CLOUD);
        assertThatThrownBy(() -> service.validateMail(cloud)).isInstanceOf(UnsupportedProviderException.class);

        MailConfig mailgun = new MailConfig();
        mailgun.setProvider(MailProvidersEnum.MAILGUN);
        CommonResponseObject expected = CommonResponseObject.buildResponse(true, "ok", null, 200, null);
        when(helper.validateMailgun(mailgun)).thenReturn(expected);
        assertThat(service.validateMail(mailgun)).isSameAs(expected);

        MailConfig smtp = new MailConfig();
        smtp.setProvider(MailProvidersEnum.SMTP);
        smtp.setHost("127.0.0.1");
        smtp.setPort(1);
        smtp.setUsername("user@example.com");
        smtp.setPassword("pw");
        smtp.setFromEmail("from@example.com");
        assertThatThrownBy(() -> service.validateMail(smtp)).isInstanceOf(MailValidationException.class);
    }

    @Test
    void validateSmtpRequiresACompleteConfiguration() {
        MailConfig incomplete = new MailConfig();
        incomplete.setHost("h");
        assertThatThrownBy(() -> service.validateSmtp(incomplete)).isInstanceOf(MailValidationException.class);
        assertThatThrownBy(() -> service.validateSmtp(null)).isInstanceOf(MailValidationException.class);
    }

    // ---------------------------------------------------------------- rollback

    @Test
    void rollbackRejectsMissingInputAndUnknownHistory() {
        assertThatThrownBy(() -> service.rollbackSystemConfig(" ", 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.rollbackSystemConfig("RIDES", null)).isInstanceOf(IllegalArgumentException.class);
        when(historyHelper.findHistory("RIDES", 9)).thenReturn(null);
        assertThatThrownBy(() -> service.rollbackSystemConfig("RIDES", 9)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void rollbackWrapsCorruptSnapshotsAndMissingCurrentConfigurations() throws Exception {
        SystemConfigHistory corrupt = new SystemConfigHistory();
        corrupt.setSnapshotJson("{not json");
        when(historyHelper.findHistory("RIDES", 1)).thenReturn(corrupt);
        assertThatThrownBy(() -> service.rollbackSystemConfig("RIDES", 1))
                .isInstanceOf(SystemConfigurationRollbackException.class)
                .hasCauseInstanceOf(com.fasterxml.jackson.core.JsonProcessingException.class);

        SystemConfigHistory valid = new SystemConfigHistory();
        valid.setSnapshotJson(objectMapper.writeValueAsString(config("RIDES", 1)));
        when(historyHelper.findHistory("RIDES", 2)).thenReturn(valid);
        when(repository.findByProductNameNotDeleted("RIDES")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.rollbackSystemConfig("RIDES", 2))
                .isInstanceOf(SystemConfigurationRollbackException.class);
    }

    @Test
    void rollbackStartsAtTheDefaultVersionWhenTheCurrentOneHasNone() throws Exception {
        SystemConfigHistory valid = new SystemConfigHistory();
        valid.setSnapshotJson(objectMapper.writeValueAsString(config("RIDES", 1)));
        when(historyHelper.findHistory("RIDES", 2)).thenReturn(valid);
        SystemConfiguration current = config("RIDES", 1);
        current.setId("id-1");
        when(repository.findByProductNameNotDeleted("RIDES")).thenReturn(Optional.of(current));

        SystemConfiguration restored = service.rollbackSystemConfig("RIDES", 2);

        assertThat(restored.getId()).isEqualTo("id-1");
        assertThat(restored.getVersion()).isNotNull();
        verify(historyHelper).saveHistory(eq(restored), anyString());
    }

    // ---------------------------------------------------------------- saveFromExcel

    private FileUploadMetadata meta(String name) {
        FileUploadMetadata m = new FileUploadMetadata();
        m.setFileName(name);
        return m;
    }

    private ExcelParseResult parsed(boolean withFailure, String collection) {
        ExcelParseResult r = new ExcelParseResult();
        CustomFieldConfigData data = new CustomFieldConfigData();
        data.setSourceCollection(collection);
        r.setSuccessConfigs(List.of(data));
        r.setFailures(withFailure ? List.of(new ExcelParseError("c", "f", "bad")) : List.of());
        return r;
    }

    private void excelLoads(ExcelParseResult result) throws IOException {
        when(fileStorageService.loadFileAsMultipartFile("fields.xlsx"))
                .thenReturn(new MockMultipartFile("file", "fields.xlsx", null, new byte[] {1, 2, 3}));
        when(helper.parseExcel(any(), anyString(), any(), any(), any())).thenReturn(result);
    }

    @Test
    void saveFromExcelRequiresMetadataAndAFileWithContent() throws IOException {
        assertThatThrownBy(() -> service.saveFromExcel(null, "RIDES", 1, new DatabaseConfig(), List.of()))
                .isInstanceOf(ServiceOperationException.class);
        assertThatThrownBy(() -> service.saveFromExcel(meta(" "), "RIDES", 1, new DatabaseConfig(), List.of()))
                .isInstanceOf(ServiceOperationException.class);

        when(fileStorageService.loadFileAsMultipartFile("fields.xlsx")).thenReturn(null);
        assertThatThrownBy(() -> service.saveFromExcel(meta("fields.xlsx"), "RIDES", 1, new DatabaseConfig(), List.of()))
                .isInstanceOf(ServiceOperationException.class);

        when(fileStorageService.loadFileAsMultipartFile("empty.xlsx"))
                .thenReturn(new MockMultipartFile("file", "empty.xlsx", null, new byte[0]));
        assertThatThrownBy(() -> service.saveFromExcel(meta("empty.xlsx"), "RIDES", 1, new DatabaseConfig(), List.of()))
                .isInstanceOf(ServiceOperationException.class);
    }

    @Test
    void saveFromExcelReturnsFailuresOnlyWhenNothingParsed() throws IOException {
        ExcelParseResult none = new ExcelParseResult();
        none.setFailures(List.of(new ExcelParseError("c", null, "bad")));
        excelLoads(none);

        CustomFieldExcelUploadResponse response = service.saveFromExcel(meta("fields.xlsx"), "RIDES", 1,
                new DatabaseConfig(), List.of("c"));

        assertThat(response.getSavedConfig()).isNull();
        assertThat(response.isPartialSuccess()).isFalse();
        assertThat(response.getFailures()).hasSize(1);
        verify(customFieldRepository, never()).save(any());
    }

    @Test
    void saveFromExcelCreatesTheFirstConfigurationForAProduct() throws IOException {
        excelLoads(parsed(true, "txns"));
        when(customFieldRepository.findByProductNameActiveLatest("RIDES")).thenReturn(Optional.empty());
        when(customFieldRepository.save(any(CustomFieldConfig.class))).thenAnswer(i -> i.getArgument(0));

        CustomFieldExcelUploadResponse response = service.saveFromExcel(meta("fields.xlsx"), "RIDES", 1,
                new DatabaseConfig(), List.of("txns"));

        assertThat(response.getSavedConfig().getVersion()).isEqualTo(1);
        assertThat(response.getSavedConfig().getIsLatest()).isTrue();
        assertThat(response.isPartialSuccess()).isTrue();
    }

    @Test
    void saveFromExcelKeepsTheExistingConfigurationWhenNothingChanged() throws IOException {
        excelLoads(parsed(false, "txns"));
        CustomFieldConfig existing = new CustomFieldConfig();
        existing.setVersion(2);
        when(customFieldRepository.findByProductNameActiveLatest("RIDES")).thenReturn(Optional.of(existing));
        when(customFieldHelper.hasMeaningfulChanges(any(), any())).thenReturn(false);

        CustomFieldExcelUploadResponse response = service.saveFromExcel(meta("fields.xlsx"), "RIDES", 1,
                new DatabaseConfig(), List.of("txns"));

        assertThat(response.getSavedConfig()).isSameAs(existing);
        assertThat(response.isPartialSuccess()).isFalse();
        verify(customFieldRepository, never()).update(any());
    }

    @Test
    void saveFromExcelArchivesTheOldVersionAndBumpsTheVersionOnChange() throws IOException {
        excelLoads(parsed(false, "txns"));
        CustomFieldConfig existing = new CustomFieldConfig();
        existing.setId("cf-1");
        existing.setProductName("RIDES");
        existing.setVersion(2);
        when(customFieldRepository.findByProductNameActiveLatest("RIDES")).thenReturn(Optional.of(existing));
        when(customFieldHelper.hasMeaningfulChanges(any(), any())).thenReturn(true);
        when(customFieldRepository.update(any(CustomFieldConfig.class))).thenAnswer(i -> i.getArgument(0));

        CustomFieldExcelUploadResponse response = service.saveFromExcel(meta("fields.xlsx"), "RIDES", 1,
                new DatabaseConfig(), List.of("txns"));

        assertThat(response.getSavedConfig().getVersion()).isEqualTo(3);
        assertThat(response.getSavedConfig().getUpdatedBy()).isEqualTo("admin-1");
        verify(customFieldHistoryRepository).save(any());
    }

    @Test
    void saveFromExcelStillUpdatesWhenArchivingTheHistoryFails() throws IOException {
        excelLoads(parsed(false, "txns"));
        CustomFieldConfig existing = new CustomFieldConfig();
        existing.setVersion(1);
        when(customFieldRepository.findByProductNameActiveLatest("RIDES")).thenReturn(Optional.of(existing));
        when(customFieldHelper.hasMeaningfulChanges(any(), any())).thenReturn(true);
        doThrow(new IllegalStateException("history down")).when(customFieldHistoryRepository).save(any());
        when(customFieldRepository.update(any(CustomFieldConfig.class))).thenAnswer(i -> i.getArgument(0));

        assertThat(service.saveFromExcel(meta("fields.xlsx"), "RIDES", 1, new DatabaseConfig(), List.of("txns"))
                .getSavedConfig().getVersion()).isEqualTo(2);
    }

    @Test
    void saveFromExcelPropagatesDatabaseErrorsAndWrapsOthers() throws IOException {
        excelLoads(parsed(false, "txns"));
        when(customFieldRepository.findByProductNameActiveLatest("RIDES"))
                .thenThrow(new DataAccessResourceFailureException("db down"));
        assertThatThrownBy(() -> service.saveFromExcel(meta("fields.xlsx"), "RIDES", 1, new DatabaseConfig(), List.of()))
                .isInstanceOf(DataAccessResourceFailureException.class);

        doThrow(new IllegalStateException("x")).when(customFieldRepository).findByProductNameActiveLatest("RIDES");
        assertThatThrownBy(() -> service.saveFromExcel(meta("fields.xlsx"), "RIDES", 1, new DatabaseConfig(), List.of()))
                .isInstanceOf(ServiceOperationException.class);

        when(helper.parseExcel(any(), anyString(), any(), any(), any())).thenReturn(null);
        assertThatThrownBy(() -> service.saveFromExcel(meta("fields.xlsx"), "RIDES", 1, new DatabaseConfig(), List.of()))
                .isInstanceOf(ServiceOperationException.class);
    }

}
