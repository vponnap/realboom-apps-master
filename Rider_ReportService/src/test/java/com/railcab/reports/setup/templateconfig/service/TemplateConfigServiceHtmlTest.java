package com.railcab.reports.setup.templateconfig.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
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
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.archival.service.ArchivalCorrectionService;
import com.railcab.reports.archival.service.ArchivalLookupService;
import com.railcab.reports.archival.service.ArchivalRetrievalService;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.exceptions.ResourceNotFoundException;
import com.railcab.reports.execution.ReportRedisService;
import com.railcab.reports.generation.reportformats.pdf.PdfGenerator;
import com.railcab.reports.htmltemplate.application.HtmlTemplateApplicationService;
import com.railcab.reports.htmltemplate.application.HtmlTemplateCheck;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateAuditTrail;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateValidationException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateWarning;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateWarningCode;
import com.railcab.reports.htmltemplate.domain.PageSetup;
import com.railcab.reports.htmltemplate.domain.TemplateKindMismatchException;
import com.railcab.reports.security.ReportsPrincipal;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.model.TemplateKind;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigHistoryRepository;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigRepository;

/** HTML-template use cases of the template service and the guards that keep STYLE endpoints away from HTML templates. */
class TemplateConfigServiceHtmlTest {

    private static final Instant NOW = Instant.parse("2026-10-25T09:00:00Z");

    private final TemplateConfigRepository repository = mock(TemplateConfigRepository.class);
    private final TemplateConfigServiceHelperImpl helper = mock(TemplateConfigServiceHelperImpl.class);
    private final HtmlTemplateApplicationService htmlTemplates = mock(HtmlTemplateApplicationService.class);
    private final HtmlTemplateAuditTrail auditTrail = mock(HtmlTemplateAuditTrail.class);
    private final ReportRedisService redis = mock(ReportRedisService.class);

    private final TemplateConfigServiceImpl service = new TemplateConfigServiceImpl(repository,
            mock(TemplateConfigHistoryRepository.class), new ObjectMapper(), helper, mock(PdfGenerator.class), redis,
            mock(ArchivalLookupService.class), mock(ArchivalRetrievalService.class), mock(ArchivalCorrectionService.class),
            htmlTemplates, auditTrail, Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void signIn() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new ReportsPrincipal("admin-1", null, List.of(), "org-a", false), null, List.of()));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    private static HtmlTemplateCheck check(String sha) {
        return new HtmlTemplateCheck(sha, 42,
                List.of(new HtmlTemplateWarning(HtmlTemplateWarningCode.UNKNOWN_PLACEHOLDER, "m", "foo")), PageSetup.DEFAULT);
    }

    private static TemplateConfig storedHtml() {
        TemplateConfig template = new TemplateConfig();
        template.setId("t-1");
        template.setTemplateCode("RIDES_SUMMARY_AB12");
        template.setTemplateName("Summary");
        template.setProductName("RIDES");
        template.setReportFormat(ReportFormatEnum.PDF);
        template.setTemplateKind(TemplateKind.HTML);
        template.setHtmlBody("<p>old</p>");
        template.setHtmlBodySha256("old-sha");
        template.setHtmlBodyBytes(10);
        template.setPaperSize("A4");
        template.setOrientation("PORTRAIT");
        template.setVersion(1);
        template.setIsDeleted(false);
        return template;
    }

    private static TemplateConfig storedStyle() {
        TemplateConfig template = new TemplateConfig();
        template.setId("s-1");
        template.setTemplateName("Default");
        template.setProductName("RIDES");
        template.setReportFormat(ReportFormatEnum.PDF);
        template.setIsDeleted(false);
        return template;
    }

    @Test
    void createHtmlStoresTheBodyAsWrittenWithItsFingerprintAndAudits() {
        when(htmlTemplates.checkForSave("<p>{{reportName}}</p>", ReportFormatEnum.PDF, null, null)).thenReturn(check("sha-1"));
        when(repository.findByProductNameTemplateNameReportFormatNotDeleted(any(), any(), any())).thenReturn(Optional.empty());
        when(repository.create(any())).thenAnswer(inv -> {
            TemplateConfig t = inv.getArgument(0);
            t.setId("t-9");
            return t;
        });
        TemplateConfig request = new TemplateConfig();
        request.setProductName("RIDES");
        request.setTemplateName("Summary");
        request.setHtmlBody("<p>{{reportName}}</p>");
        request.setHtmlBodySha256("client-sent-value");

        TemplateConfig saved = service.createHtml(request);

        assertThat(saved.getTemplateKind()).isEqualTo(TemplateKind.HTML);
        assertThat(saved.getReportFormat()).isEqualTo(ReportFormatEnum.PDF);
        assertThat(saved.getHtmlBody()).isEqualTo("<p>{{reportName}}</p>");
        assertThat(saved.getHtmlBodySha256()).isEqualTo("sha-1");
        assertThat(saved.getHtmlBodyBytes()).isEqualTo(42);
        assertThat(saved.getHtmlWarnings()).containsExactly("UNKNOWN_PLACEHOLDER: foo");
        assertThat(saved.getPaperSize()).isEqualTo("A4");
        assertThat(saved.getVersion()).isEqualTo(1);
        assertThat(saved.getCreatedBy()).isEqualTo("admin-1");
        ArgumentCaptor<HtmlTemplateAuditTrail.Change> change = ArgumentCaptor.forClass(HtmlTemplateAuditTrail.Change.class);
        verify(auditTrail).record(change.capture());
        assertThat(change.getValue().action()).isEqualTo(HtmlTemplateAuditTrail.Action.CREATE);
        assertThat(change.getValue().actor()).isEqualTo("admin-1");
        assertThat(change.getValue().at()).isEqualTo(NOW);
        assertThat(change.getValue().before()).isNull();
        assertThat(change.getValue().after()).isEqualTo(new HtmlTemplateAuditTrail.BodyFingerprint("sha-1", 42));
    }

    @Test
    void createHtmlThatFailsTheCheckSavesAndAuditsNothing() {
        when(htmlTemplates.checkForSave(any(), any(), any(), any()))
                .thenThrow(HtmlTemplateValidationException.of("htmlBody", "bad"));
        TemplateConfig request = new TemplateConfig();
        request.setHtmlBody("<script/>");

        assertThatThrownBy(() -> service.createHtml(request)).isInstanceOf(HtmlTemplateValidationException.class);
        verify(repository, never()).create(any());
        verify(auditTrail, never()).record(any());
        assertThatThrownBy(() -> service.createHtml(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void updateHtmlWithANewBodyIsASemanticChange() {
        TemplateConfig existing = storedHtml();
        when(repository.findByIdNotDeleted("t-1")).thenReturn(Optional.of(existing));
        when(htmlTemplates.checkForSave("<p>new</p>", ReportFormatEnum.PDF, "A4", "PORTRAIT")).thenReturn(check("new-sha"));
        when(repository.update(any())).thenAnswer(inv -> inv.getArgument(0));
        TemplateConfig request = new TemplateConfig();
        request.setId("t-1");
        request.setHtmlBody("<p>new</p>");
        request.setDescription("New description text");
        request.setRenderTimeZone("Asia/Dubai");

        TemplateConfig updated = service.updateHtml(request);

        assertThat(updated.getHtmlBody()).isEqualTo("<p>new</p>");
        assertThat(updated.getVersion()).isEqualTo(2);
        assertThat(updated.getLastUpdateSemantic()).isTrue();
        assertThat(updated.getDescription()).isEqualTo("New description text");
        assertThat(updated.getRenderTimeZone()).isEqualTo("Asia/Dubai");
        assertThat(updated.getUpdatedBy()).isEqualTo("admin-1");
        verify(helper).saveTemplateHistory(eq(existing), anyString());
        ArgumentCaptor<HtmlTemplateAuditTrail.Change> change = ArgumentCaptor.forClass(HtmlTemplateAuditTrail.Change.class);
        verify(auditTrail).record(change.capture());
        assertThat(change.getValue().action()).isEqualTo(HtmlTemplateAuditTrail.Action.UPDATE);
        assertThat(change.getValue().before()).isEqualTo(new HtmlTemplateAuditTrail.BodyFingerprint("old-sha", 10));
        assertThat(change.getValue().after()).isEqualTo(new HtmlTemplateAuditTrail.BodyFingerprint("new-sha", 42));
        assertThat(change.getValue().version()).isEqualTo(2);
    }

    @Test
    void updateHtmlWithTheSameBodyAndPageKeepsTheVersion() {
        TemplateConfig existing = storedHtml();
        when(repository.findByIdNotDeleted("t-1")).thenReturn(Optional.of(existing));
        when(htmlTemplates.checkForSave("<p>old</p>", ReportFormatEnum.PDF, "A4", "PORTRAIT")).thenReturn(check("old-sha"));
        when(repository.update(any())).thenAnswer(inv -> inv.getArgument(0));
        TemplateConfig request = new TemplateConfig();
        request.setId("t-1");
        request.setActive(false);

        TemplateConfig updated = service.updateHtml(request);

        assertThat(updated.getVersion()).isEqualTo(1);
        assertThat(updated.getActive()).isFalse();
        verify(helper, never()).saveTemplateHistory(any(), anyString());
    }

    @Test
    void updateHtmlRefusesStyleMissingOrMovedTemplates() {
        when(repository.findByIdNotDeleted("s-1")).thenReturn(Optional.of(storedStyle()));
        when(repository.findByIdNotDeleted("t-1")).thenReturn(Optional.of(storedHtml()));
        TemplateConfig style = new TemplateConfig();
        style.setId("s-1");
        TemplateConfig missing = new TemplateConfig();
        missing.setId("nope");
        TemplateConfig moved = new TemplateConfig();
        moved.setId("t-1");
        moved.setProductName("OTHER");

        assertThatThrownBy(() -> service.updateHtml(style)).isInstanceOf(TemplateKindMismatchException.class);
        assertThatThrownBy(() -> service.updateHtml(missing)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.updateHtml(moved)).isInstanceOf(IllegalArgumentException.class);
        verify(auditTrail, never()).record(any());
    }

    @Test
    void deleteHtmlSoftDeletesAndAudits() {
        when(repository.findByIdNotDeleted("t-1")).thenReturn(Optional.of(storedHtml()));
        when(repository.update(any())).thenAnswer(inv -> inv.getArgument(0));

        TemplateConfig deleted = service.deleteHtml("t-1");

        assertThat(deleted.getIsDeleted()).isTrue();
        assertThat(deleted.getActive()).isFalse();
        assertThat(deleted.getDeletedBy()).isEqualTo("admin-1");
        ArgumentCaptor<HtmlTemplateAuditTrail.Change> change = ArgumentCaptor.forClass(HtmlTemplateAuditTrail.Change.class);
        verify(auditTrail).record(change.capture());
        assertThat(change.getValue().action()).isEqualTo(HtmlTemplateAuditTrail.Action.DELETE);
        assertThat(change.getValue().after()).isNull();
    }

    @Test
    void deleteHtmlRefusesStyleAndMissingTemplates() {
        when(repository.findByIdNotDeleted("s-1")).thenReturn(Optional.of(storedStyle()));

        assertThatThrownBy(() -> service.deleteHtml("s-1")).isInstanceOf(TemplateKindMismatchException.class);
        assertThatThrownBy(() -> service.deleteHtml("nope"))
                .isInstanceOf(com.railcab.reports.exceptions.DataNotFoundException.class);
        assertThatThrownBy(() -> service.deleteHtml(" ")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void styleEndpointsRefuseHtmlTemplates() throws Exception {
        TemplateConfig html = storedHtml();
        when(repository.findById("t-1")).thenReturn(Optional.of(html));
        TemplateConfig newHtml = new TemplateConfig();
        newHtml.setProductName("RIDES");
        newHtml.setTemplateName("X");
        newHtml.setReportFormat(ReportFormatEnum.PDF);
        newHtml.setTemplateKind(TemplateKind.HTML);
        TemplateConfig updateOfHtml = new TemplateConfig();
        updateOfHtml.setId("t-1");
        updateOfHtml.setProductName("RIDES");
        TemplateConfig bodyOnStyle = new TemplateConfig();
        bodyOnStyle.setId("s-1");
        bodyOnStyle.setHtmlBody("<p/>");

        assertThatThrownBy(() -> service.create(newHtml)).isInstanceOf(TemplateKindMismatchException.class)
                .hasMessageContaining("/html/create");
        assertThatThrownBy(() -> service.update(updateOfHtml)).isInstanceOf(TemplateKindMismatchException.class)
                .hasMessageContaining("/html/update");
        assertThatThrownBy(() -> service.update(bodyOnStyle)).isInstanceOf(TemplateKindMismatchException.class);
        assertThatThrownBy(() -> service.deleteById("t-1")).isInstanceOf(TemplateKindMismatchException.class)
                .hasMessageContaining("/html/delete");
        assertThatThrownBy(() -> service.rollbackTemplate("t-1", 1)).isInstanceOf(TemplateKindMismatchException.class);
        assertThatThrownBy(() -> service.generatePreview(newHtml)).isInstanceOf(TemplateKindMismatchException.class)
                .hasMessageContaining("/html/preview");
        verify(repository, never()).update(any());
        verify(repository, never()).create(any());
    }

    @Test
    void styleCreateNeverStoresHtmlContent() {
        when(repository.findByProductNameTemplateNameReportFormatNotDeleted(any(), any(), any())).thenReturn(Optional.empty());
        when(repository.create(any())).thenAnswer(inv -> inv.getArgument(0));
        TemplateConfig request = storedStyle();
        request.setId(null);
        request.setHtmlBody("<p>sneaked in</p>");
        request.setHtmlBodySha256("x");

        TemplateConfig saved = service.create(request);

        assertThat(saved.getTemplateKind()).isEqualTo(TemplateKind.STYLE);
        assertThat(saved.getHtmlBody()).isNull();
        assertThat(saved.getHtmlBodySha256()).isNull();
        verify(auditTrail, never()).record(any());
    }

    @Test
    void listResponsesLeaveHtmlBodiesOutWithoutTouchingStoredObjects() {
        TemplateConfig html = storedHtml();
        TemplateConfig style = storedStyle();
        when(repository.findAllNotDeleted()).thenReturn(List.of(html, style));

        Page<TemplateConfig> page = service.getAll(PageRequest.of(0, 20));

        assertThat(page.getContent()).hasSize(2);
        assertThat(page.getContent().get(0).getHtmlBody()).isNull();
        assertThat(page.getContent().get(0).getHtmlBodySha256()).isEqualTo("old-sha");
        assertThat(page.getContent().get(1)).isSameAs(style);
        assertThat(html.getHtmlBody()).isEqualTo("<p>old</p>");
    }

    @Test
    void productTemplateLookupForSystemConfigurationIgnoresHtmlTemplates() {
        TemplateConfig html = storedHtml();
        html.setVersion(9);
        TemplateConfig style = storedStyle();
        style.setVersion(2);
        when(repository.findByProductNameActiveNotDeleted("RIDES")).thenReturn(new ArrayList<>(List.of(html, style)));
        when(repository.findByProductNameActiveNotDeleted("HTMLONLY")).thenReturn(new ArrayList<>(List.of(storedHtml())));

        assertThat(service.getTemplatesByProductName("RIDES")).containsExactly(style);
        assertThat(service.getTemplatesByProductName("HTMLONLY")).isEmpty();
    }
}
