package com.railcab.reports.setup.templateconfig.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.archival.dto.ArchivalRetrieveResponse;
import com.railcab.reports.archival.model.ArchivalTier;
import com.railcab.reports.archival.service.ArchivalCorrectionService;
import com.railcab.reports.archival.service.ArchivalLookupService;
import com.railcab.reports.archival.service.ArchivalRetrievalService;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.exceptions.DataNotFoundException;
import com.railcab.reports.exceptions.DuplicateConfigException;
import com.railcab.reports.exceptions.ResourceNotFoundException;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.execution.ReportRedisService;
import com.railcab.reports.generation.reportformats.pdf.PdfGenerator;
import com.railcab.reports.htmltemplate.application.HtmlTemplateApplicationService;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateAuditTrail;
import com.railcab.reports.htmltemplate.domain.TemplateKindMismatchException;
import com.railcab.reports.setup.systemconfig.exception.SystemConfigurationRollbackException;
import com.railcab.reports.setup.templateconfig.exception.TemplateConfigCreateException;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.model.TemplateConfigHistory;
import com.railcab.reports.setup.templateconfig.model.TemplateKind;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigHistoryRepository;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigRepository;
import com.railcab.reports.testsupport.TestAuth;

/** STYLE-template use cases of the template service. */
class TemplateConfigServiceStyleTest {

    private TemplateConfigRepository repository;
    private TemplateConfigHistoryRepository historyRepository;
    private TemplateConfigServiceHelperImpl helper;
    private PdfGenerator pdfGenerator;
    private ReportRedisService redis;
    private ArchivalLookupService lookup;
    private ArchivalRetrievalService retrieval;
    private ArchivalCorrectionService correction;
    private TemplateConfigServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(TemplateConfigRepository.class);
        historyRepository = mock(TemplateConfigHistoryRepository.class);
        helper = mock(TemplateConfigServiceHelperImpl.class);
        pdfGenerator = mock(PdfGenerator.class);
        redis = mock(ReportRedisService.class);
        lookup = mock(ArchivalLookupService.class);
        retrieval = mock(ArchivalRetrievalService.class);
        correction = mock(ArchivalCorrectionService.class);
        service = new TemplateConfigServiceImpl(repository, historyRepository, new ObjectMapper(), helper, pdfGenerator,
                redis, lookup, retrieval, correction, mock(HtmlTemplateApplicationService.class),
                mock(HtmlTemplateAuditTrail.class), Clock.fixed(Instant.parse("2026-10-25T09:00:00Z"), ZoneOffset.UTC));
        TestAuth.login("admin-1", "org-a");
        when(repository.create(any(TemplateConfig.class))).thenAnswer(i -> {
            TemplateConfig t = i.getArgument(0);
            t.setId("t-new");
            return t;
        });
        when(repository.update(any(TemplateConfig.class))).thenAnswer(i -> i.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        TestAuth.clear();
    }

    private static TemplateConfig style(String id) {
        TemplateConfig t = new TemplateConfig();
        t.setId(id);
        t.setProductName("RIDES");
        t.setTemplateName("Default");
        t.setReportFormat(ReportFormatEnum.PDF);
        t.setVersion(2);
        t.setIsDeleted(false);
        return t;
    }

    private static TemplateConfig html(String id) {
        TemplateConfig t = style(id);
        t.setTemplateKind(TemplateKind.HTML);
        return t;
    }

    // ------------------------------------------------------------------ create

    @Test
    void createStampsCodeVersionFlagsAndOwnerThenCaches() {
        TemplateConfig request = style(null);
        request.setHtmlBody("<p>dropped</p>");
        when(repository.findByProductNameTemplateNameReportFormatNotDeleted(anyString(), anyString(), any()))
                .thenReturn(Optional.empty());

        TemplateConfig created = service.create(request);

        assertThat(created.getTemplateCode()).startsWith("RIDES_DEFAULT");
        assertThat(created.getActive()).isTrue();
        assertThat(created.getIsDeleted()).isFalse();
        assertThat(created.getCreatedBy()).isEqualTo("admin-1");
        assertThat(created.getHtmlBody()).isNull();
        assertThat(created.getTemplateKind()).isEqualTo(TemplateKind.STYLE);
        verify(redis).create(anyString(), eq(created), eq("t-new"));

        doThrow(new IllegalStateException("redis")).when(redis).create(anyString(), any(), anyString());
        assertThat(service.create(style(null))).isNotNull();
    }

    @Test
    void createRejectsNullHtmlIncompleteAndDuplicateTemplates() {
        assertThatThrownBy(() -> service.create(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.create(html(null))).isInstanceOf(TemplateKindMismatchException.class);
        TemplateConfig incomplete = style(null);
        incomplete.setReportFormat(null);
        assertThatThrownBy(() -> service.create(incomplete)).isInstanceOf(IllegalArgumentException.class);
        TemplateConfig noName = style(null);
        noName.setTemplateName(" ");
        assertThatThrownBy(() -> service.create(noName)).isInstanceOf(IllegalArgumentException.class);

        when(repository.findByProductNameTemplateNameReportFormatNotDeleted(anyString(), anyString(), any()))
                .thenReturn(Optional.of(style("existing")));
        assertThatThrownBy(() -> service.create(style(null))).isInstanceOf(DuplicateConfigException.class);
    }

    @Test
    void createTranslatesStoreFailures() {
        when(repository.findByProductNameTemplateNameReportFormatNotDeleted(anyString(), anyString(), any()))
                .thenReturn(Optional.empty());
        doThrow(new DuplicateKeyException("dup")).when(repository).create(any());
        assertThatThrownBy(() -> service.create(style(null))).isInstanceOf(DuplicateConfigException.class);
        doThrow(new DataAccessResourceFailureException("db")).when(repository).create(any());
        assertThatThrownBy(() -> service.create(style(null))).isInstanceOf(TemplateConfigCreateException.class);
    }

    @Test
    void writesNeedASignedInUser() {
        TestAuth.clear();
        assertThatThrownBy(() -> service.create(style(null))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.update(style("x"))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.deleteById("x")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.rollbackTemplate("x", 1)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.createHtml(html(null))).isInstanceOf(IllegalStateException.class);
    }

    // ------------------------------------------------------------------ reads

    @Test
    void getByIdFallsBackToTheArchiveAndRefreshesTheCache() {
        assertThatThrownBy(() -> service.getById(" ")).isInstanceOf(IllegalArgumentException.class);

        TemplateConfig stored = style("t-1");
        when(repository.findByIdNotDeleted("t-1")).thenReturn(Optional.of(stored));
        assertThat(service.getById("t-1")).isSameAs(stored);
        verify(redis).create(anyString(), eq(stored), eq("t-1"));

        when(repository.findByIdNotDeleted("old")).thenReturn(Optional.empty());
        TemplateConfig archived = style("old");
        when(lookup.findByIdWithFallback(anyString(), eq("old"), eq(TemplateConfig.class))).thenReturn(archived);
        doThrow(new IllegalStateException("redis")).when(redis).delete(anyString(), eq("old"), any());
        assertThat(service.getById("old")).isSameAs(archived);

        when(repository.findByIdNotDeleted("none")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getById("none")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getAllPagesTheNonDeletedTemplatesWithoutHtmlBodies() {
        assertThatThrownBy(() -> service.getAll(null)).isInstanceOf(IllegalArgumentException.class);
        when(repository.findAllNotDeleted()).thenReturn(new ArrayList<>());
        assertThatThrownBy(() -> service.getAll(PageRequest.of(0, 5))).isInstanceOf(DataNotFoundException.class);

        TemplateConfig htmlTemplate = html("h");
        htmlTemplate.setHtmlBody("<p>big</p>");
        when(repository.findAllNotDeleted()).thenReturn(List.of(style("a"), htmlTemplate, style("c")));

        Page<TemplateConfig> page = service.getAll(PageRequest.of(0, 2));

        assertThat(page.getContent()).extracting(TemplateConfig::getId).containsExactly("a", "h");
        assertThat(page.getContent().get(1).getHtmlBody()).isNull();
        assertThat(htmlTemplate.getHtmlBody()).isEqualTo("<p>big</p>");
        assertThat(page.getTotalElements()).isEqualTo(3);
    }

    @Test
    void templatesByProductReturnOnlyTheLatestStyleTemplate() {
        TemplateConfig v1 = style("v1");
        v1.setVersion(1);
        TemplateConfig v3 = style("v3");
        v3.setVersion(3);
        TemplateConfig noVersion = style("nv");
        noVersion.setVersion(null);
        when(repository.findByProductNameActiveNotDeleted("RIDES")).thenReturn(List.of(v1, html("h"), noVersion, v3));
        assertThat(service.getTemplatesByProductName("RIDES")).containsExactly(v3);

        when(repository.findByProductNameActiveNotDeleted("EMPTY")).thenReturn(List.of());
        assertThat(service.getTemplatesByProductName("EMPTY")).isEmpty();
        when(repository.findByProductNameActiveNotDeleted("NULL")).thenReturn(null);
        assertThat(service.getTemplatesByProductName("NULL")).isNull();
        when(repository.findByProductNameActiveNotDeleted("HTMLONLY")).thenReturn(List.of(html("h")));
        assertThat(service.getTemplatesByProductName("HTMLONLY")).isEmpty();

        when(repository.findByProductNameActiveNotDeleted("DB")).thenThrow(new DataAccessResourceFailureException("db"));
        assertThatThrownBy(() -> service.getTemplatesByProductName("DB"))
                .isInstanceOf(DataAccessResourceFailureException.class);
        when(repository.findByProductNameActiveNotDeleted("BOOM")).thenThrow(new IllegalStateException("x"));
        assertThatThrownBy(() -> service.getTemplatesByProductName("BOOM")).isInstanceOf(ServiceOperationException.class);
    }

    // ------------------------------------------------------------------ update

    @Test
    void aSemanticUpdateArchivesTheOldVersionAndBumpsTheVersion() {
        TemplateConfig existing = style("t-1");
        existing.setHeaderBgColor("#111111");
        when(repository.findById("t-1")).thenReturn(Optional.of(existing));
        when(helper.isTemplateSemanticChange(any(), any())).thenReturn(true);
        TemplateConfig update = style("t-1");
        update.setHeaderBgColor("#222222");
        update.setBorderColor("#333333");
        update.setRowStripColor("#444444");
        update.setXlsheaderBgColor("#555555");

        TemplateConfig updated = service.update(update);

        verify(helper).saveTemplateHistory(any(), anyString());
        assertThat(updated.getVersion()).isEqualTo(3);
        assertThat(updated.getHeaderBgColor()).isEqualTo("#222222");
        assertThat(updated.getBorderColor()).isEqualTo("#333333");
        assertThat(updated.getUpdatedBy()).isEqualTo("admin-1");
        verify(redis).delete(anyString(), eq("t-1"), eq(TemplateConfig.class));
    }

    @Test
    void aCosmeticUpdateKeepsTheVersionAndSurvivesARedisOutage() {
        TemplateConfig existing = style("t-1");
        when(repository.findById("t-1")).thenReturn(Optional.of(existing));
        when(helper.isTemplateSemanticChange(any(), any())).thenReturn(false);
        doThrow(new IllegalStateException("redis")).when(redis).delete(anyString(), anyString(), any());

        TemplateConfig updated = service.update(style("t-1"));

        assertThat(updated.getVersion()).isEqualTo(2);
        verify(helper, never()).saveTemplateHistory(any(), anyString());
    }

    @Test
    void updateGuardsTheKindProductAndExistence() {
        TemplateConfig withBody = style("t-1");
        withBody.setHtmlBody("<p>x</p>");
        assertThatThrownBy(() -> service.update(withBody)).isInstanceOf(TemplateKindMismatchException.class);
        assertThatThrownBy(() -> service.update(html("t-1"))).isInstanceOf(TemplateKindMismatchException.class);

        when(repository.findById("stored-html")).thenReturn(Optional.of(html("stored-html")));
        assertThatThrownBy(() -> service.update(style("stored-html"))).isInstanceOf(TemplateKindMismatchException.class);

        when(repository.findById("t-1")).thenReturn(Optional.of(style("t-1")));
        TemplateConfig otherProduct = style("t-1");
        otherProduct.setProductName("OTHER");
        assertThatThrownBy(() -> service.update(otherProduct)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void updatingAnUnknownTemplateMayCorrectAnArchivedOne() {
        when(repository.findById("gone")).thenReturn(Optional.empty());
        when(retrieval.retrieveById(anyString(), eq("gone"))).thenReturn(null);
        assertThatThrownBy(() -> service.update(style("gone"))).isInstanceOf(IllegalArgumentException.class);
        when(retrieval.retrieveById(anyString(), eq("gone")))
                .thenReturn(ArchivalRetrieveResponse.builder().tier(ArchivalTier.HOT).build());
        assertThatThrownBy(() -> service.update(style("gone"))).isInstanceOf(IllegalArgumentException.class);

        when(retrieval.retrieveById(anyString(), eq("gone")))
                .thenReturn(ArchivalRetrieveResponse.builder().tier(ArchivalTier.WARM).build());
        TemplateConfig restored = style("gone");
        when(lookup.findByIdWithFallback(anyString(), eq("gone"), eq(TemplateConfig.class))).thenReturn(restored);
        TemplateConfig request = style("gone");
        request.setChangeReason("typo");

        assertThat(service.update(request)).isSameAs(restored);
        verify(correction).createCorrection(any(), eq("admin-1"));
    }

    // ------------------------------------------------------------------ delete, preview, rollback

    @Test
    void deleteSoftDeletesStyleTemplatesOnly() {
        assertThatThrownBy(() -> service.deleteById(" ")).isInstanceOf(IllegalArgumentException.class);
        when(repository.findById("none")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.deleteById("none")).isInstanceOf(DataNotFoundException.class);

        TemplateConfig gone = style("gone");
        gone.setIsDeleted(true);
        when(repository.findById("gone")).thenReturn(Optional.of(gone));
        assertThatThrownBy(() -> service.deleteById("gone")).isInstanceOf(IllegalStateException.class);
        when(repository.findById("h")).thenReturn(Optional.of(html("h")));
        assertThatThrownBy(() -> service.deleteById("h")).isInstanceOf(TemplateKindMismatchException.class);

        TemplateConfig live = style("live");
        when(repository.findById("live")).thenReturn(Optional.of(live));
        TemplateConfig deleted = service.deleteById("live");
        assertThat(deleted.getIsDeleted()).isTrue();
        assertThat(deleted.getActive()).isFalse();
        assertThat(deleted.getDeletedBy()).isEqualTo("admin-1");

        TemplateConfig failing = style("failing");
        when(repository.findById("failing")).thenReturn(Optional.of(failing));
        doThrow(new IllegalStateException("db")).when(repository).update(any());
        assertThatThrownBy(() -> service.deleteById("failing")).isInstanceOf(ServiceOperationException.class);
    }

    @Test
    void previewsAreGeneratedForPdfAndRefusedForHtml() throws Exception {
        TemplateConfig pdf = style("t");
        when(pdfGenerator.generatePdfGeneric(any(), any(), any(), any())).thenReturn(new byte[] {1, 2, 3});

        assertThat(service.generatePreview(pdf)).containsExactly(1, 2, 3);
        assertThatThrownBy(() -> service.generatePreview(html("h"))).isInstanceOf(TemplateKindMismatchException.class);
    }

    @Test
    void rollbackRestoresTheSnapshotKeepingIdentity() throws Exception {
        TemplateConfig current = style("t-1");
        current.setTenantId("tenant");
        when(repository.findById("t-1")).thenReturn(Optional.of(current));
        TemplateConfigHistory history = new TemplateConfigHistory();
        TemplateConfig old = style("old-id");
        old.setTemplateName("Old name");
        old.setHeaderBgColor("#abcdef");
        history.setSnapshotJson(new ObjectMapper().writeValueAsString(old));
        when(historyRepository.findByTemplateIdAndVersion("t-1", 1)).thenReturn(Optional.of(history));

        TemplateConfig restored = service.rollbackTemplate("t-1", 1);

        assertThat(restored.getId()).isEqualTo("t-1");
        assertThat(restored.getTemplateName()).isEqualTo("Default");
        assertThat(restored.getHeaderBgColor()).isEqualTo("#abcdef");
        assertThat(restored.getVersion()).isEqualTo(3);
        assertThat(restored.getActive()).isTrue();
        verify(helper).saveTemplateHistory(eq(current), anyString());
        verify(redis).create(anyString(), eq(restored), eq("t-1"));

        doThrow(new IllegalStateException("redis")).when(redis).delete(anyString(), anyString(), any());
        current.setVersion(null);
        assertThat(service.rollbackTemplate("t-1", 1).getVersion()).isNotNull();
    }

    @Test
    void rollbackRejectsUnknownHtmlMissingHistoryAndCorruptSnapshots() {
        when(repository.findById("none")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.rollbackTemplate("none", 1)).isInstanceOf(IllegalArgumentException.class);
        when(repository.findById("h")).thenReturn(Optional.of(html("h")));
        assertThatThrownBy(() -> service.rollbackTemplate("h", 1)).isInstanceOf(TemplateKindMismatchException.class);

        when(repository.findById("t-1")).thenReturn(Optional.of(style("t-1")));
        when(historyRepository.findByTemplateIdAndVersion("t-1", 9)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.rollbackTemplate("t-1", 9)).isInstanceOf(IllegalArgumentException.class);

        TemplateConfigHistory corrupt = new TemplateConfigHistory();
        corrupt.setSnapshotJson("{not json");
        when(historyRepository.findByTemplateIdAndVersion("t-1", 2)).thenReturn(Optional.of(corrupt));
        assertThatThrownBy(() -> service.rollbackTemplate("t-1", 2)).isInstanceOf(SystemConfigurationRollbackException.class);
    }
}
