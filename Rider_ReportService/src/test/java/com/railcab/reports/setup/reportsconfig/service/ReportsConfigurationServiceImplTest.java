package com.railcab.reports.setup.reportsconfig.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.archival.dto.ArchivalRetrieveResponse;
import com.railcab.reports.archival.model.ArchivalTier;
import com.railcab.reports.archival.service.ArchivalCorrectionService;
import com.railcab.reports.archival.service.ArchivalLookupService;
import com.railcab.reports.archival.service.ArchivalRetrievalService;
import com.railcab.reports.constants.EnumHelper.CronScheduleType;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.constants.EnumHelper.ReportTypeEnum;
import com.railcab.reports.constants.EnumHelper.XlsxOverflowMode;
import com.railcab.reports.exceptions.BadRequestException;
import com.railcab.reports.exceptions.ConflictException;
import com.railcab.reports.exceptions.DataNotFoundException;
import com.railcab.reports.exceptions.DuplicateConfigException;
import com.railcab.reports.exceptions.ResourceNotFoundException;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.execution.ReportAccessScopeService;
import com.railcab.reports.execution.ReportRedisService;
import com.railcab.reports.htmltemplate.application.HtmlTemplateSelectionValidator;
import com.railcab.reports.setup.reportsconfig.dto.ReportFormatInfoDTO;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.ReportSpecHistory;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.repository.ReportsConfigurationRepository;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.systemconfig.repository.SystemConfigurationRepository;
import com.railcab.reports.testsupport.TestAuth;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReportsConfigurationServiceImplTest {

    @Mock
    private ReportsConfigurationRepository repository;
    @Mock
    private SystemConfigurationRepository systemConfigurationRepository;
    @Mock
    private ReportConfigurationServiceHelperImpl helper;
    @Mock
    private ReportRedisService redis;
    @Mock
    private ArchivalLookupService archivalLookup;
    @Mock
    private ArchivalRetrievalService archivalRetrieval;
    @Mock
    private ArchivalCorrectionService archivalCorrection;
    @Mock
    private ReportAccessScopeService accessScope;
    @Mock
    private HtmlTemplateSelectionValidator htmlValidator;

    private ReportsConfigurationServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ReportsConfigurationServiceImpl(repository, systemConfigurationRepository, new ObjectMapper(),
                helper, redis, archivalLookup, archivalRetrieval, archivalCorrection, accessScope, htmlValidator);
        TestAuth.login("admin-1", "org-a");
        when(repository.save(any(ReportsConfiguration.class))).thenAnswer(i -> {
            ReportsConfiguration c = i.getArgument(0);
            if (c.getId() == null) {
                c.setId("cfg-1");
            }
            return c;
        });
        when(repository.update(any(ReportsConfiguration.class))).thenAnswer(i -> i.getArgument(0));
        when(accessScope.canAccess(any(ReportSpec.class))).thenReturn(true);
        when(accessScope.filterConfiguration(any())).thenAnswer(i -> i.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        TestAuth.clear();
    }

    private static ReportSpec spec(String code, String fileName) {
        ReportSpec s = new ReportSpec();
        s.setReportCode(code);
        s.setOutputFileName(fileName);
        s.setReportFormat(ReportFormatEnum.CSV);
        return s;
    }

    private static ReportsConfiguration config(String id, String product, ReportSpec... specs) {
        ReportsConfiguration c = new ReportsConfiguration();
        c.setId(id);
        c.setProductName(product);
        c.setIsDeleted(false);
        c.setVersion(2);
        c.setReportSpecifications(new ArrayList<>(List.of(specs)));
        return c;
    }

    // ---------------------------------------------------------------- create

    @Test
    void creatingAConfigurationNormalisesItsSpecsAndCachesIt() {
        ReportSpec noCode = spec(null, "daily");
        noCode.setCronScheduleType(CronScheduleType.SCHEDULE_BUILDER);
        noCode.setReportFrequency(ReportFrequencyEnum.DAILY);
        noCode.setTime("06:00");
        ReportSpec versioned = spec("RC-2", "weekly");
        versioned.setVersion(7);
        ReportsConfiguration incoming = config(null, "RIDES", noCode, versioned);
        when(repository.findByProductNameAndReportCode(anyString(), any())).thenReturn(Optional.empty());

        ReportsConfiguration saved = service.createOrUpdateReportConfiguration(incoming, false);

        assertThat(saved.getActive()).isTrue();
        assertThat(saved.getCreatedBy()).isEqualTo("admin-1");
        assertThat(saved.getIsDeleted()).isFalse();
        assertThat(saved.getVersion()).isNotNull();
        assertThat(noCode.getReportCode()).startsWith("RIDES_");
        assertThat(noCode.getVersion()).isNotNull();
        assertThat(noCode.getReportType()).isEqualTo(ReportTypeEnum.GENERAL);
        assertThat(noCode.getCronExpression()).isEqualTo("0 00 06 * * ?");
        assertThat(versioned.getVersion()).isEqualTo(7);
        verify(htmlValidator).validate(incoming.getReportSpecifications());
        verify(redis).create(anyString(), eq(saved), eq("cfg-1"));
    }

    @Test
    void anAutoSaveCreatesAnInactiveDraftAndSurvivesARedisOutage() {
        ReportsConfiguration incoming = config(null, "RIDES", spec("RC", "daily"));
        when(repository.findByProductNameAndReportCode("RIDES", "RC")).thenReturn(Optional.empty());
        doThrow(new IllegalStateException("redis")).when(redis).create(anyString(), any(), anyString());

        ReportsConfiguration saved = service.createOrUpdateReportConfiguration(incoming, true);

        assertThat(saved.getActive()).isFalse();
    }

    @Test
    void savingOverAnExistingConfigurationKeepsItsIdentity() {
        ReportsConfiguration existing = config("cfg-9", "RIDES", spec("RC", "daily"));
        existing.setIsDeleted(true);
        when(repository.findByProductNameAndReportCode("RIDES", "RC")).thenReturn(Optional.of(existing));

        ReportsConfiguration saved = service.createOrUpdateReportConfiguration(
                config(null, "RIDES", spec("RC", "daily")), false);
        assertThat(saved.getId()).isEqualTo("cfg-9");
        assertThat(saved.getActive()).isFalse();

        existing.setIsDeleted(false);
        ReportsConfiguration draft = service.createOrUpdateReportConfiguration(
                config(null, "RIDES", spec("RC", "daily")), true);
        assertThat(draft.getId()).isEqualTo("cfg-9");
    }

    @Test
    void aFinalSaveOverALiveConfigurationIsADuplicate() {
        ReportsConfiguration existing = config("cfg-9", "RIDES", spec("RC", "daily"));
        when(repository.findByProductNameAndReportCode("RIDES", "RC")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.createOrUpdateReportConfiguration(
                config(null, "RIDES", spec("RC", "daily")), false)).isInstanceOf(DuplicateConfigException.class);
    }

    @Test
    void writesNeedASignedInUser() {
        TestAuth.clear();
        assertThatThrownBy(() -> service.createOrUpdateReportConfiguration(config(null, "P", spec("R", "f")), true))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.updateReportConfiguration("id", config("id", "P")))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.deleteConfigById("id")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.rollbackReport("R", 1)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.deleteReportSpec("P", "R")).isInstanceOf(IllegalStateException.class);
    }

    // ---------------------------------------------------------------- update

    @Test
    void updateValidatesItsArguments() {
        assertThatThrownBy(() -> service.updateReportConfiguration(" ", config("x", "P")))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.updateReportConfiguration("x", null)).isInstanceOf(BadRequestException.class);

        when(repository.findByIdNotDeleted("x")).thenReturn(Optional.of(config("x", "RIDES", spec("RC", "daily"))));
        assertThatThrownBy(() -> service.updateReportConfiguration("x", config("x", "OTHER", spec("RC", "daily"))))
                .isInstanceOf(BadRequestException.class);
        ReportsConfiguration noSpecs = config("x", "RIDES");
        assertThatThrownBy(() -> service.updateReportConfiguration("x", noSpecs)).isInstanceOf(BadRequestException.class);
        noSpecs.setReportSpecifications(null);
        assertThatThrownBy(() -> service.updateReportConfiguration("x", noSpecs)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void updateOfAnUnknownConfigurationFailsUnlessItIsArchived() {
        when(repository.findByIdNotDeleted("gone")).thenReturn(Optional.empty());
        when(archivalRetrieval.retrieveById(anyString(), eq("gone"))).thenReturn(null);
        assertThatThrownBy(() -> service.updateReportConfiguration("gone", config("gone", "P", spec("R", "f"))))
                .isInstanceOf(DataNotFoundException.class);

        when(archivalRetrieval.retrieveById(anyString(), eq("gone")))
                .thenReturn(ArchivalRetrieveResponse.builder().tier(ArchivalTier.HOT).build());
        assertThatThrownBy(() -> service.updateReportConfiguration("gone", config("gone", "P", spec("R", "f"))))
                .isInstanceOf(DataNotFoundException.class);

        when(archivalRetrieval.retrieveById(anyString(), eq("gone")))
                .thenReturn(ArchivalRetrieveResponse.builder().tier(ArchivalTier.NOT_FOUND).build());
        assertThatThrownBy(() -> service.updateReportConfiguration("gone", config("gone", "P", spec("R", "f"))))
                .isInstanceOf(DataNotFoundException.class);

        when(archivalRetrieval.retrieveById(anyString(), eq("gone")))
                .thenReturn(ArchivalRetrieveResponse.builder().tier(ArchivalTier.COLD).build());
        ReportsConfiguration restored = config("gone", "P");
        when(archivalLookup.findByIdWithFallback(anyString(), eq("gone"), eq(ReportsConfiguration.class)))
                .thenReturn(restored);
        assertThat(service.updateReportConfiguration("gone", config("gone", "P", spec("R", "f")))).isSameAs(restored);
        verify(archivalCorrection).createCorrection(any(), eq("admin-1"));
    }

    @Test
    void updateRejectsInvalidDateRangesAndRowLimitOverrides() {
        ReportsConfiguration existing = config("x", "RIDES", spec("RC", "daily"));
        when(repository.findByIdNotDeleted("x")).thenReturn(Optional.of(existing));

        ReportSpec badRange = spec("RC", "daily");
        badRange.setManualFromDate(LocalDate.of(2026, 2, 1));
        badRange.setManualToDate(LocalDate.of(2026, 1, 1));
        assertThatThrownBy(() -> service.updateReportConfiguration("x", config("x", "RIDES", badRange)))
                .isInstanceOf(BadRequestException.class);

        SystemConfiguration system = new SystemConfiguration();
        system.setMaxAllowedRowCountForPdf(100L);
        when(systemConfigurationRepository.findAllByProductNameNotDeleted("RIDES")).thenReturn(List.of(system));
        ReportSpec tooMany = spec("RC", "daily");
        tooMany.setReportFormat(ReportFormatEnum.PDF);
        tooMany.setMaxAllowedRowCountForPdf(200L);
        assertThatThrownBy(() -> service.updateReportConfiguration("x", config("x", "RIDES", tooMany)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void updateRequiresUniqueOutputFileNames() {
        ReportsConfiguration existing = config("x", "RIDES", spec("RC", "daily"));
        when(repository.findByIdNotDeleted("x")).thenReturn(Optional.of(existing));
        when(systemConfigurationRepository.findAllByProductNameNotDeleted("RIDES")).thenReturn(null);

        ReportSpec unnamed = spec("RC", " ");
        assertThatThrownBy(() -> service.updateReportConfiguration("x", config("x", "RIDES", unnamed)))
                .isInstanceOf(BadRequestException.class);

        when(helper.normalizeNewReportSpec(anyString(), any(ReportSpec.class))).thenAnswer(i -> i.getArgument(1));
        assertThatThrownBy(() -> service.updateReportConfiguration("x",
                config("x", "RIDES", spec("A", "same"), spec("B", "same")))).isInstanceOf(ConflictException.class);
    }

    @Test
    void updateAddsNewSpecsAndMergesExistingOnes() {
        ReportSpec current = spec("RC", "daily");
        current.setVersion(3);
        ReportsConfiguration existing = config("x", "RIDES", current);
        existing.setVersion(null);
        when(repository.findByIdNotDeleted("x")).thenReturn(Optional.of(existing));
        when(systemConfigurationRepository.findAllByProductNameNotDeleted("RIDES")).thenReturn(List.of());
        ReportSpec snapshot = spec("RC", "daily");
        snapshot.setVersion(3);
        when(helper.deepCopy(current)).thenReturn(snapshot);
        when(helper.generate(anyString(), anyString())).thenReturn("GENERATED");
        when(helper.normalizeNewReportSpec(anyString(), any(ReportSpec.class))).thenAnswer(i -> i.getArgument(1));

        ReportSpec updated = spec("RC", "daily-renamed");
        ReportSpec brandNew = spec(null, "brand-new");
        ReportSpec nullEntry = null;
        ReportsConfiguration incoming = config("x", "RIDES", updated, brandNew);
        incoming.getReportSpecifications().add(nullEntry);

        ReportsConfiguration result = service.updateReportConfiguration("x", incoming);

        assertThat(result.getReportSpecifications()).containsExactly(current, brandNew);
        assertThat(brandNew.getReportCode()).isEqualTo("GENERATED");
        assertThat(result.getUpdatedBy()).isEqualTo("admin-1");
        assertThat(result.getVersion()).isNotNull();
        assertThat(result.getActive()).isTrue();
        verify(helper).applyUpdatableFields(updated, current);
        verify(redis).update(anyString(), eq(result), eq("x"));
    }

    @Test
    void aSemanticChangeBumpsTheSpecVersionAndArchivesTheOldOne() {
        ReportSpec current = spec("RC", "daily");
        ReportsConfiguration existing = config("x", "RIDES", current);
        when(repository.findByIdNotDeleted("x")).thenReturn(Optional.of(existing));
        ReportSpec snapshot = spec("RC", "daily");
        snapshot.setVersion(3);
        snapshot.setSourceCollection("before");
        when(helper.deepCopy(current)).thenReturn(snapshot);
        current.setSourceCollection("after");

        ReportsConfiguration result = service.updateReportConfiguration("x", config("x", "RIDES", spec("RC", "daily")));

        verify(helper).saveReportHistory(eq("RIDES"), eq(snapshot), anyString());
        assertThat(result.getReportSpecifications().get(0).getVersion()).isEqualTo(4);
        assertThat(result.getReportSpecifications().get(0).getUpdatedBy()).isEqualTo("admin-1");

        snapshot.setVersion(null);
        ReportsConfiguration again = service.updateReportConfiguration("x", config("x", "RIDES", spec("RC", "daily")));
        assertThat(again.getReportSpecifications().get(0).getVersion()).isNotNull();
    }

    @Test
    void anUnchangedSpecKeepsItsVersionAndRedisFailuresAreIgnored() {
        ReportSpec current = spec("RC", "daily");
        ReportsConfiguration existing = config("x", "RIDES", current);
        when(repository.findByIdNotDeleted("x")).thenReturn(Optional.of(existing));
        ReportSpec snapshot = spec("RC", "daily");
        snapshot.setVersion(5);
        when(helper.deepCopy(current)).thenReturn(snapshot);
        doThrow(new IllegalStateException("redis")).when(redis).update(anyString(), any(), anyString());

        ReportsConfiguration result = service.updateReportConfiguration("x", config("x", "RIDES", spec("RC", "daily")));

        assertThat(result.getReportSpecifications().get(0).getVersion()).isEqualTo(5);
        verify(helper, never()).saveReportHistory(anyString(), any(), anyString());
    }

    @Test
    void updateIsRefusedForReportsTheUserMayNotAccessAndWrapsPersistenceFailures() {
        ReportSpec current = spec("RC", "daily");
        ReportsConfiguration existing = config("x", "RIDES", current);
        when(repository.findByIdNotDeleted("x")).thenReturn(Optional.of(existing));
        when(accessScope.canAccess(current)).thenReturn(false);
        assertThatThrownBy(() -> service.updateReportConfiguration("x", config("x", "RIDES", spec("RC", "daily"))))
                .isInstanceOf(AccessDeniedException.class);

        when(accessScope.canAccess(current)).thenReturn(true);
        when(helper.deepCopy(current)).thenReturn(spec("RC", "daily"));
        doThrow(new DataAccessResourceFailureException("db")).when(repository).update(any());
        assertThatThrownBy(() -> service.updateReportConfiguration("x", config("x", "RIDES", spec("RC", "daily"))))
                .isInstanceOf(ServiceOperationException.class);
    }

    // ---------------------------------------------------------------- reads

    @Test
    void getByIdUsesTheCacheThenTheDatabaseThenTheArchive() {
        assertThatThrownBy(() -> service.getReportConfigurationById(" ")).isInstanceOf(IllegalArgumentException.class);

        ReportSpec live = spec("A", "a");
        ReportSpec deleted = spec("B", "b");
        deleted.setDeleted(true);
        ReportsConfiguration cached = config("x", "RIDES", live, deleted);
        when(redis.getById(anyString(), eq("x"), eq(ReportsConfiguration.class))).thenReturn(cached);
        ReportsConfiguration found = service.getReportConfigurationById("x");
        assertThat(found.getReportSpecifications()).containsExactly(live);

        when(redis.getById(anyString(), eq("db"), eq(ReportsConfiguration.class)))
                .thenThrow(new IllegalStateException("down"));
        when(repository.findByIdNotDeleted("db")).thenReturn(Optional.of(config("db", "P", spec("A", "a"))));
        assertThat(service.getReportConfigurationById("db")).isNotNull();
        verify(redis).create(anyString(), any(), eq("db"));

        when(repository.findByIdNotDeleted("arch")).thenReturn(Optional.empty());
        ReportsConfiguration archived = config("arch", "P", spec("A", "a"));
        when(archivalLookup.findByIdWithFallback(anyString(), eq("arch"), eq(ReportsConfiguration.class)))
                .thenReturn(archived);
        doThrow(new IllegalStateException("down")).when(redis).create(anyString(), eq(archived), anyString());
        assertThat(service.getReportConfigurationById("arch")).isSameAs(archived);

        when(repository.findByIdNotDeleted("none")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getReportConfigurationById("none")).isInstanceOf(ResourceNotFoundException.class);

        ReportsConfiguration noSpecs = config("ns", "P");
        noSpecs.setReportSpecifications(null);
        when(redis.getById(anyString(), eq("ns"), eq(ReportsConfiguration.class))).thenReturn(noSpecs);
        assertThat(service.getReportConfigurationById("ns").getReportSpecifications()).isNull();
    }

    @Test
    void getAllPagesOnlyWhatTheUserMayAccess() {
        assertThatThrownBy(() -> service.getAllReportConfigurations(null)).isInstanceOf(IllegalArgumentException.class);

        when(repository.findAllNotDeleted()).thenReturn(null);
        assertThat(service.getAllReportConfigurations(PageRequest.of(0, 2)).getContent()).isEmpty();
        when(repository.findAllNotDeleted()).thenReturn(List.of());
        assertThat(service.getAllReportConfigurations(PageRequest.of(0, 2)).getContent()).isEmpty();

        ReportsConfiguration a = config("a", "A", spec("1", "1"));
        ReportsConfiguration b = config("b", "B", spec("2", "2"));
        ReportsConfiguration empty = config("c", "C");
        ReportsConfiguration d = config("d", "D", spec("4", "4"));
        when(repository.findAllNotDeleted()).thenReturn(List.of(a, b, empty, d));
        doThrow(new IllegalStateException("redis")).when(redis).create(anyString(), eq(d), eq("d"));

        Page<ReportsConfiguration> first = service.getAllReportConfigurations(PageRequest.of(0, 2));
        assertThat(first.getContent()).containsExactly(a, b);
        assertThat(first.getTotalElements()).isEqualTo(3);
        assertThat(service.getAllReportConfigurations(PageRequest.of(1, 2)).getContent()).containsExactly(d);
        assertThat(service.getAllReportConfigurations(PageRequest.of(5, 2)).getContent()).isEmpty();
    }

    @Test
    void getAllTranslatesFailures() {
        when(repository.findAllNotDeleted()).thenThrow(new DataAccessResourceFailureException("db"));
        assertThatThrownBy(() -> service.getAllReportConfigurations(PageRequest.of(0, 2)))
                .isInstanceOf(ServiceOperationException.class);
        doThrow(new IllegalStateException("x")).when(repository).findAllNotDeleted();
        assertThatThrownBy(() -> service.getAllReportConfigurations(PageRequest.of(0, 2)))
                .isInstanceOf(ServiceOperationException.class);
    }

    @Test
    void reportFormatsSummariseTheProductSystemConfiguration() {
        assertThatThrownBy(() -> service.getReportFormats(" ")).isInstanceOf(IllegalArgumentException.class);

        SystemConfiguration system = new SystemConfiguration();
        system.setReportFormat(List.of(ReportFormatEnum.PDF, ReportFormatEnum.XLSX));
        system.setReportType(List.of(ReportTypeEnum.GENERAL, ReportTypeEnum.SUMMARY));
        system.setMaxAllowedHeaderCountForPdf(10);
        system.setMaxAllowedRowCountForPdf(1000L);
        system.setMaxAllowedHeaderCountForXLSX(20);
        system.setMaxAllowedRowCountForXLSX(2000L);
        system.setXlsxRowsPerFileLimit(500L);
        system.setXlsxRowsPerSheetLimit(100L);
        system.setXlsxOverflowMode(List.of(XlsxOverflowMode.MULTIPLE_SHEETS));
        when(systemConfigurationRepository.findAllByProductNameNotDeleted("RIDES")).thenReturn(List.of(system));

        List<ReportFormatInfoDTO> infos = service.getReportFormats("RIDES");

        assertThat(infos).hasSize(1);
        ReportFormatInfoDTO info = infos.get(0);
        assertThat(info.reportFormat()).containsExactlyInAnyOrder(ReportFormatEnum.PDF, ReportFormatEnum.XLSX);
        assertThat(info.maxAllowedHeaderCountForPdf()).isEqualTo(10);
        assertThat(info.maxAllowedRowCountForXlsx()).isEqualTo(2000L);
        assertThat(info.xlsxRowsPerFileLimit()).isEqualTo(500L);
        assertThat(info.xlsxRowsPerSheetLimit()).isEqualTo(100L);
        assertThat(info.xlsxOverflowMode()).containsExactly(XlsxOverflowMode.MULTIPLE_SHEETS);

        SystemConfiguration csvOnly = new SystemConfiguration();
        csvOnly.setReportFormat(List.of(ReportFormatEnum.CSV));
        when(systemConfigurationRepository.findAllByProductNameNotDeleted("CSV")).thenReturn(List.of(csvOnly));
        ReportFormatInfoDTO csv = service.getReportFormats("CSV").get(0);
        assertThat(csv.maxAllowedRowCountForPdf()).isNull();
        assertThat(csv.xlsxOverflowMode()).isNull();

        when(systemConfigurationRepository.findAllByProductNameNotDeleted("NONE")).thenReturn(List.of());
        assertThat(service.getReportFormats("NONE").get(0).reportFormat()).isEmpty();
    }

    @Test
    void reportFormatsTranslateFailures() {
        when(systemConfigurationRepository.findAllByProductNameNotDeleted("DB"))
                .thenThrow(new DataAccessResourceFailureException("db"));
        assertThatThrownBy(() -> service.getReportFormats("DB")).isInstanceOf(ServiceOperationException.class);
        when(systemConfigurationRepository.findAllByProductNameNotDeleted("X")).thenThrow(new IllegalStateException("x"));
        assertThatThrownBy(() -> service.getReportFormats("X")).isInstanceOf(ServiceOperationException.class);
    }

    @Test
    void configByProductNameIsNullForBlankAndTranslatesFailures() {
        assertThat(service.getConfigByProductName(" ")).isNull();
        ReportsConfiguration c = config("x", "RIDES");
        when(repository.findByProductNameActive("RIDES")).thenReturn(Optional.of(c));
        when(repository.findByProductNameActive("NONE")).thenReturn(Optional.empty());
        assertThat(service.getConfigByProductName("RIDES")).isSameAs(c);
        assertThat(service.getConfigByProductName("NONE")).isNull();

        when(repository.findByProductNameActive("DB")).thenThrow(new DataAccessResourceFailureException("db"));
        assertThatThrownBy(() -> service.getConfigByProductName("DB")).isInstanceOf(DataAccessResourceFailureException.class);
        when(repository.findByProductNameActive("X")).thenThrow(new IllegalStateException("x"));
        assertThatThrownBy(() -> service.getConfigByProductName("X")).isInstanceOf(ServiceOperationException.class);
    }

    // ---------------------------------------------------------------- delete

    @Test
    void deleteSoftDeletesTheConfigurationAndEveryReportInIt() {
        assertThatThrownBy(() -> service.deleteConfigById(" ")).isInstanceOf(IllegalArgumentException.class);
        when(repository.findByIdNotDeleted("none")).thenReturn(Optional.empty());
        assertThat(service.deleteConfigById("none")).isFalse();

        ReportSpec one = spec("A", "a");
        ReportsConfiguration existing = config("x", "RIDES", one);
        when(repository.findByIdNotDeleted("x")).thenReturn(Optional.of(existing));

        assertThat(service.deleteConfigById("x")).isTrue();

        assertThat(existing.getIsDeleted()).isTrue();
        assertThat(existing.getActive()).isFalse();
        assertThat(existing.getDeletedBy()).isEqualTo("admin-1");
        assertThat(one.getDeleted()).isTrue();
        assertThat(one.getDeprecated()).isTrue();
        verify(redis).delete(anyString(), eq("x"), eq(ReportsConfiguration.class));

        existing.setReportSpecifications(null);
        doThrow(new IllegalStateException("redis")).when(redis).delete(anyString(), anyString(), any());
        assertThat(service.deleteConfigById("x")).isTrue();
    }

    @Test
    void deleteIsRefusedWhenAnyReportIsOutOfScopeAndFailuresAreWrapped() {
        ReportSpec mine = spec("A", "a");
        ReportSpec theirs = spec("B", "b");
        ReportsConfiguration existing = config("x", "RIDES", mine, theirs);
        when(repository.findByIdNotDeleted("x")).thenReturn(Optional.of(existing));
        when(accessScope.canAccess(theirs)).thenReturn(false);
        assertThatThrownBy(() -> service.deleteConfigById("x")).isInstanceOf(ServiceOperationException.class)
                .hasCauseInstanceOf(AccessDeniedException.class);
        assertThat(mine.getDeleted()).isNull();

        when(accessScope.canAccess(theirs)).thenReturn(true);
        doThrow(new DataAccessResourceFailureException("db")).when(repository).update(any());
        assertThatThrownBy(() -> service.deleteConfigById("x")).isInstanceOf(ServiceOperationException.class)
                .hasCauseInstanceOf(DataAccessResourceFailureException.class);
    }

    @Test
    void deleteReportSpecSoftDeletesOneReportAfterArchivingIt() {
        ReportSpec target = spec("A", "a");
        ReportsConfiguration config = config("x", "RIDES", target, spec("B", "b"));
        when(helper.findByProduct("RIDES")).thenReturn(config);

        ReportSpec deleted = service.deleteReportSpec("RIDES", "A");

        assertThat(deleted).isSameAs(target);
        assertThat(target.getDeleted()).isTrue();
        assertThat(target.getActive()).isFalse();
        assertThat(target.getDeletedBy()).isEqualTo("admin-1");
        verify(helper).saveReportHistory(eq("RIDES"), eq(target), anyString());
        verify(redis).update(anyString(), eq(config), eq("x"));

        doThrow(new IllegalStateException("redis")).when(redis).update(anyString(), any(), anyString());
        target.setDeleted(false);
        assertThat(service.deleteReportSpec("RIDES", "A")).isSameAs(target);
    }

    @Test
    void deleteReportSpecRejectsUnknownForbiddenAndAlreadyDeletedReports() {
        ReportSpec target = spec("A", "a");
        when(helper.findByProduct("RIDES")).thenReturn(config("x", "RIDES", target));

        assertThatThrownBy(() -> service.deleteReportSpec("RIDES", "ZZZ")).isInstanceOf(IllegalArgumentException.class);

        when(accessScope.canAccess(target)).thenReturn(false);
        assertThatThrownBy(() -> service.deleteReportSpec("RIDES", "A")).isInstanceOf(AccessDeniedException.class);

        when(accessScope.canAccess(target)).thenReturn(true);
        target.setDeleted(true);
        assertThatThrownBy(() -> service.deleteReportSpec("RIDES", "A")).isInstanceOf(IllegalStateException.class);
    }

    // ---------------------------------------------------------------- rollback

    @Test
    void rollbackValidatesAndFindsTheReportAndItsHistory() {
        assertThatThrownBy(() -> service.rollbackReport(" ", 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.rollbackReport("RC", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.rollbackReport("RC", 0)).isInstanceOf(IllegalArgumentException.class);

        when(helper.findConfigByReportCode("RC")).thenReturn(null);
        assertThatThrownBy(() -> service.rollbackReport("RC", 1)).isInstanceOf(DataNotFoundException.class);

        ReportsConfiguration noSpecs = config("x", "RIDES");
        noSpecs.setReportSpecifications(null);
        when(helper.findConfigByReportCode("RC")).thenReturn(noSpecs);
        assertThatThrownBy(() -> service.rollbackReport("RC", 1)).isInstanceOf(DataNotFoundException.class);

        ReportsConfiguration otherSpecs = config("x", "RIDES", spec("OTHER", "o"));
        when(helper.findConfigByReportCode("RC")).thenReturn(otherSpecs);
        assertThatThrownBy(() -> service.rollbackReport("RC", 1)).isInstanceOf(DataNotFoundException.class);

        ReportsConfiguration config = config("x", "RIDES", spec("RC", "daily"));
        when(helper.findConfigByReportCode("RC")).thenReturn(config);
        when(helper.findHistory("RC", 1)).thenReturn(null);
        assertThatThrownBy(() -> service.rollbackReport("RC", 1)).isInstanceOf(DataNotFoundException.class);

        ReportSpecHistory corrupt = new ReportSpecHistory();
        corrupt.setSnapshotJson("{not json");
        when(helper.findHistory("RC", 2)).thenReturn(corrupt);
        assertThatThrownBy(() -> service.rollbackReport("RC", 2)).isInstanceOf(ServiceOperationException.class);
    }

    @Test
    void rollbackRestoresTheSnapshotButKeepsIdentityAndStatistics() throws Exception {
        ReportSpec current = spec("RC", "daily");
        current.setVersion(6);
        current.setTotalRuns(40);
        current.setSuccessCount(30);
        current.setSuccessRate(75.0);
        ReportsConfiguration config = config("x", "RIDES", current);
        when(helper.findConfigByReportCode("RC")).thenReturn(config);
        ReportSpec old = spec("RC-OLD", "old-name");
        old.setSourceCollection("restored-collection");
        ReportSpecHistory history = new ReportSpecHistory();
        history.setSnapshotJson(new ObjectMapper().writeValueAsString(old));
        when(helper.findHistory("RC", 2)).thenReturn(history);
        when(helper.deepCopy(current)).thenReturn(spec("RC", "daily"));

        ReportSpec restored = service.rollbackReport("RC", 2);

        assertThat(restored.getSourceCollection()).isEqualTo("restored-collection");
        assertThat(restored.getReportCode()).isEqualTo("RC");
        assertThat(restored.getOutputFileName()).isEqualTo("daily");
        assertThat(restored.getVersion()).isEqualTo(7);
        assertThat(restored.getTotalRuns()).isEqualTo(40);
        assertThat(restored.getUpdatedBy()).isEqualTo("admin-1");
        verify(helper).saveReportHistory(eq("RIDES"), any(ReportSpec.class), anyString());
    }

    @Test
    void rollbackFailsWhenPersistingFails() throws Exception {
        ReportSpec current = spec("RC", "daily");
        ReportsConfiguration config = config("x", "RIDES", current);
        when(helper.findConfigByReportCode("RC")).thenReturn(config);
        ReportSpecHistory history = new ReportSpecHistory();
        history.setSnapshotJson(new ObjectMapper().writeValueAsString(spec("RC", "d")));
        when(helper.findHistory("RC", 2)).thenReturn(history);
        when(helper.deepCopy(current)).thenReturn(spec("RC", "daily"));
        doThrow(new DataAccessResourceFailureException("db")).when(repository).update(any());

        assertThatThrownBy(() -> service.rollbackReport("RC", 2)).isInstanceOf(ServiceOperationException.class);
    }
}
