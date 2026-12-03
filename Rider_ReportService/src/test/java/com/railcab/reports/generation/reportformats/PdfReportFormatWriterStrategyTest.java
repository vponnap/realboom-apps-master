package com.railcab.reports.generation.reportformats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.generation.reportformats.pdf.PdfGenerator;
import com.railcab.reports.htmltemplate.application.HtmlTemplateApplicationService;
import com.railcab.reports.htmltemplate.application.HtmlTemplateResolver;
import com.railcab.reports.htmltemplate.application.HtmlTemplateSelectionValidator;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateFieldError;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateRenderException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateValidationException;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.model.TemplateKind;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigRepository;

/**
 * The PDF branch of report generation: an HTML template renders through the HTML renderer, a style template goes down
 * exactly the old code path, and the report-configuration validation keeps HTML templates to PDF output.
 */
class PdfReportFormatWriterStrategyTest {

    private final TemplateConfigRepository repository = mock(TemplateConfigRepository.class);
    private final PdfGenerator pdfGenerator = mock(PdfGenerator.class);
    private final HtmlTemplateApplicationService htmlTemplates = mock(HtmlTemplateApplicationService.class);
    private final PdfReportFormatWriterStrategy strategy = new PdfReportFormatWriterStrategy(pdfGenerator,
            new HtmlTemplateResolver(repository), htmlTemplates);
    private final HtmlTemplateSelectionValidator validator = new HtmlTemplateSelectionValidator(repository);

    private static TemplateConfig template(String code, TemplateKind kind) {
        TemplateConfig template = new TemplateConfig();
        template.setTemplateCode(code);
        template.setTemplateKind(kind);
        template.setIsDeleted(false);
        return template;
    }

    private static ReportSpec spec(String templateCode, String htmlTemplateCode) {
        ReportSpec spec = new ReportSpec();
        spec.setTemplateCode(templateCode);
        spec.setHtmlTemplateCode(htmlTemplateCode);
        spec.setReportCode("R1");
        return spec;
    }

    @Test
    void formatIsPdf() {
        assertThat(strategy.format()).isEqualTo(ReportFormatEnum.PDF);
    }

    @Test
    void anHtmlTemplateCodeRendersThroughTheHtmlRenderer() {
        TemplateConfig html = template("HTML_1", TemplateKind.HTML);
        when(repository.findByTemplateCodeNotDeleted("HTML_1")).thenReturn(Optional.of(html));
        ReportSpec spec = spec("STYLE_1", "HTML_1");
        Iterator<Map<String, Object>> rows = Collections.emptyIterator();
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        strategy.write(rows, out, spec, "aes", "file.pdf");

        verify(htmlTemplates).renderReport(html, rows, spec, out);
        verify(pdfGenerator, never()).writePdf(any(), any(), any(), any(), any());
    }

    @Test
    void aStyleTemplateGoesDownTheOldPathUnchanged() {
        when(repository.findByTemplateCode("STYLE_1")).thenReturn(Optional.of(template("STYLE_1", TemplateKind.STYLE)));
        ReportSpec spec = spec("STYLE_1", null);
        Iterator<Map<String, Object>> rows = Collections.emptyIterator();
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        strategy.write(rows, out, spec, "aes", "file.pdf");

        verify(pdfGenerator).writePdf(null, rows, out, spec, "aes");
        verify(htmlTemplates, never()).renderReport(any(), any(), any(), any());
    }

    @Test
    void anUnknownOrMissingTemplateCodeAlsoGoesDownTheOldPath() {
        when(repository.findByTemplateCode("GONE")).thenReturn(Optional.empty());
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        strategy.write(null, out, spec("GONE", " "), null, "f");
        strategy.write(null, out, null, null, "f");

        verify(pdfGenerator).writePdf(null, null, out, null, null);
        verify(htmlTemplates, never()).renderReport(any(), any(), any(), any());
    }

    @Test
    void aTemplateCodeThatNamesAnHtmlTemplateRendersAsHtmlUnlessDeleted() {
        TemplateConfig html = template("HTML_2", TemplateKind.HTML);
        when(repository.findByTemplateCode("HTML_2")).thenReturn(Optional.of(html));
        TemplateConfig deleted = template("HTML_3", TemplateKind.HTML);
        deleted.setIsDeleted(true);
        when(repository.findByTemplateCode("HTML_3")).thenReturn(Optional.of(deleted));
        HtmlTemplateResolver resolver = new HtmlTemplateResolver(repository);

        assertThat(resolver.resolveForPdf(spec("HTML_2", null))).contains(html);
        assertThat(resolver.resolveForPdf(spec("HTML_3", null))).isEmpty();
    }

    @Test
    void aBrokenHtmlTemplateSelectionFailsTheRunInsteadOfFallingBack() {
        when(repository.findByTemplateCodeNotDeleted("STYLE_1")).thenReturn(Optional.of(template("STYLE_1", TemplateKind.STYLE)));
        HtmlTemplateResolver resolver = new HtmlTemplateResolver(repository);

        assertThatThrownBy(() -> resolver.resolveForPdf(spec(null, "MISSING")))
                .isInstanceOf(HtmlTemplateRenderException.class).hasMessageContaining("MISSING was not found");
        assertThatThrownBy(() -> resolver.resolveForPdf(spec(null, "STYLE_1")))
                .isInstanceOf(HtmlTemplateRenderException.class).hasMessageContaining("not an HTML template");
        verify(pdfGenerator, never()).writePdf(any(), any(), any(), any(), any());
    }

    @Test
    void validatorAcceptsAnHtmlTemplateForPdfAndIgnoresSpecsWithoutOne() {
        when(repository.findByTemplateCodeNotDeleted("HTML_1")).thenReturn(Optional.of(template("HTML_1", TemplateKind.HTML)));
        when(repository.findByTemplateCodeNotDeleted("STYLE_1")).thenReturn(Optional.of(template("STYLE_1", TemplateKind.STYLE)));
        ReportSpec pdf = spec("STYLE_1", "HTML_1");
        pdf.setReportFormats(List.of(ReportFormatEnum.PDF, ReportFormatEnum.XLSX));
        ReportSpec undeclared = spec("STYLE_1", "HTML_1");

        validator.validate(List.of(pdf, undeclared, spec("STYLE_1", null)));
        validator.validate(null);
        validator.validate(java.util.Arrays.asList((ReportSpec) null));
    }

    @Test
    void validatorRefusesMissingWrongKindNonPdfAndHtmlInTheStyleSlot() {
        when(repository.findByTemplateCodeNotDeleted("HTML_1")).thenReturn(Optional.of(template("HTML_1", TemplateKind.HTML)));
        when(repository.findByTemplateCodeNotDeleted("STYLE_1")).thenReturn(Optional.of(template("STYLE_1", TemplateKind.STYLE)));
        ReportSpec missing = spec(null, "NOPE");
        ReportSpec wrongKind = spec(null, "STYLE_1");
        ReportSpec excelOnly = spec(null, "HTML_1");
        excelOnly.setReportFormat(ReportFormatEnum.XLSX);
        ReportSpec htmlInStyleSlot = spec("HTML_1", null);

        assertThatThrownBy(() -> validator.validate(List.of(missing, wrongKind, excelOnly, htmlInStyleSlot)))
                .isInstanceOf(HtmlTemplateValidationException.class)
                .satisfies(ex -> assertThat(((HtmlTemplateValidationException) ex).getFieldErrors())
                        .extracting(HtmlTemplateFieldError::field)
                        .containsExactly("htmlTemplateCode", "htmlTemplateCode", "htmlTemplateCode", "templateCode"));
    }
}
