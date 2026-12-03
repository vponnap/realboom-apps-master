package com.railcab.reports.htmltemplate.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.htmltemplate.adapter.out.mustache.JMustacheTemplateFiller;
import com.railcab.reports.htmltemplate.adapter.out.render.BoundedRenderExecutor;
import com.railcab.reports.htmltemplate.adapter.out.render.BundledFonts;
import com.railcab.reports.htmltemplate.adapter.out.render.OpenHtmlToPdfRenderer;
import com.railcab.reports.htmltemplate.adapter.out.sanitise.JsoupHtmlSanitiser;
import com.railcab.reports.htmltemplate.domain.DataUriPolicy;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateFieldError;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateLimitException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateLimits;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateValidationException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateWarning;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateWarningCode;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;

/** The use cases wired to the real sanitiser, filler, renderer and executor (as in production, no network). */
class HtmlTemplateApplicationServiceTest {

    private static final HtmlTemplateLimits LIMITS = new HtmlTemplateLimits(256 * 1024, 64 * 1024, 5, 3, 20,
            Duration.ofSeconds(60), "Asia/Kolkata");

    private static BoundedRenderExecutor executor;
    private static HtmlTemplateApplicationService service;
    private static String starter;

    @BeforeAll
    static void wire() throws IOException {
        DataUriPolicy policy = new DataUriPolicy(LIMITS.maxDataUriBytes());
        executor = new BoundedRenderExecutor(2, 4);
        try (var in = HtmlTemplateApplicationServiceTest.class.getResourceAsStream("/templates/html/starter-report.html")) {
            starter = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        HtmlTemplateLimits starterLimits = new HtmlTemplateLimits(256 * 1024, LIMITS.maxDataUriBytes(), LIMITS.maxRows(),
                LIMITS.maxPreviewRows(), LIMITS.maxPages(), LIMITS.renderTimeout(), LIMITS.defaultTimeZone());
        service = new HtmlTemplateApplicationService(new JsoupHtmlSanitiser(policy), new JMustacheTemplateFiller(),
                new OpenHtmlToPdfRenderer(BundledFonts.load(), policy), executor,
                new HtmlReportModelBuilder(Clock.fixed(Instant.parse("2026-10-25T06:00:00Z"), ZoneOffset.UTC),
                        product -> List.of(), "Asia/Kolkata"),
                starterLimits, starter);
    }

    @AfterAll
    static void stop() {
        executor.close();
    }

    private static String text(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(document);
        }
    }

    @Test
    void theStarterTemplatePassesTheSaveCheck() {
        HtmlTemplateCheck check = service.checkForSave(starter, ReportFormatEnum.PDF, null, null);

        assertThat(check.sha256()).hasSize(64);
        assertThat(check.bytes()).isPositive();
        assertThat(check.warnings()).isEmpty();
        assertThat(check.pageSetup().paperSize()).isEqualTo("A4");
    }

    @Test
    void theStarterTemplateRendersTheBuiltInSample() throws IOException {
        HtmlPreviewResult result = service.preview(new HtmlPreviewCommand(starter, null, null, "RIDES", null, null, null));

        assertThat(result.saveable()).isTrue();
        assertThat(result.pageCount()).isEqualTo(1);
        assertThat(result.warnings()).noneMatch(HtmlTemplateWarning::isRemoval);
        String text = text(result.pdf());
        assertThat(text).contains("Daily ride summary (sample)", "Asha Rao", "హైదరాబాద్", "Total amount", "Page 1 / 1");
    }

    @Test
    void saveCheckRefusesForbiddenConstructsAndSaysWhatWouldBeRemoved() {
        String html = "<p>{{reportName}}</p><script>alert(1)</script><img src='https://evil/x.png' onerror='x()'>";

        assertThatThrownBy(() -> service.checkForSave(html, ReportFormatEnum.PDF, "A4", "PORTRAIT"))
                .isInstanceOf(HtmlTemplateValidationException.class)
                .satisfies(ex -> {
                    HtmlTemplateValidationException invalid = (HtmlTemplateValidationException) ex;
                    assertThat(invalid.getFieldErrors()).extracting(HtmlTemplateFieldError::field).containsExactly("htmlBody");
                    assertThat(invalid.getRemoved()).extracting(HtmlTemplateWarning::code).contains(
                            HtmlTemplateWarningCode.REMOVED_ELEMENT, HtmlTemplateWarningCode.REMOVED_URL,
                            HtmlTemplateWarningCode.REMOVED_ATTRIBUTE);
                });
    }

    @Test
    void saveCheckReportsEveryFieldProblemAtOnce() {
        String tooBig = "x".repeat(256 * 1024 + 1);

        assertThatThrownBy(() -> service.checkForSave(tooBig, ReportFormatEnum.XLSX, "B9", null))
                .isInstanceOf(HtmlTemplateValidationException.class)
                .satisfies(ex -> assertThat(((HtmlTemplateValidationException) ex).getFieldErrors())
                        .extracting(HtmlTemplateFieldError::field)
                        .containsExactlyInAnyOrder("htmlBody", "paperSize", "reportFormat"));
        assertThatThrownBy(() -> service.checkForSave(" ", null, null, null))
                .isInstanceOf(HtmlTemplateValidationException.class).hasMessageContaining("required");
    }

    @Test
    void saveCheckRefusesPlaceholderSyntaxErrorsButOnlyWarnsAboutUnknownNames() {
        assertThatThrownBy(() -> service.checkForSave("{{#rows}}x", null, null, null))
                .isInstanceOf(HtmlTemplateValidationException.class).hasMessageContaining("never closed");

        HtmlTemplateCheck check = service.checkForSave("<p>{{nonsense}}</p>", null, null, null);
        assertThat(check.warnings()).extracting(HtmlTemplateWarning::code)
                .containsExactly(HtmlTemplateWarningCode.UNKNOWN_PLACEHOLDER);
    }

    @Test
    void previewStillRendersAForbiddenTemplateButMarksItNotSaveable() throws IOException {
        HtmlPreviewResult result = service.preview(new HtmlPreviewCommand(
                "<h2>{{reportName}}</h2><script>x</script><p>{{#rows}}{{fields.ghost}}{{/rows}}</p>", "A5", "LANDSCAPE",
                null, null, null,
                new HtmlSampleData("Sample", null, null, null, List.of(new HtmlSampleData.Column("a", "A")),
                        List.of(Map.of("a", "1")), null, null, null)));

        assertThat(result.saveable()).isFalse();
        assertThat(text(result.pdf())).contains("Sample");
        assertThat(result.warnings()).extracting(HtmlTemplateWarning::code)
                .contains(HtmlTemplateWarningCode.REMOVED_ELEMENT, HtmlTemplateWarningCode.UNKNOWN_FIELD);
    }

    @Test
    void valuesCannotInjectMarkupEvenThroughUnescapedPlaceholders() throws IOException {
        HtmlPreviewResult result = service.preview(new HtmlPreviewCommand("<div>{{{reportName}}}</div>", null, null,
                null, null, null, new HtmlSampleData("<img src='http://127.0.0.1:9/x'>Injected<script>bad()</script>",
                        null, null, null, List.of(new HtmlSampleData.Column("a", "A")), List.of(), null, null, null)));

        assertThat(text(result.pdf())).contains("Injected").doesNotContain("bad()");
        assertThat(result.warnings()).extracting(HtmlTemplateWarning::code)
                .contains(HtmlTemplateWarningCode.UNESCAPED_PLACEHOLDER, HtmlTemplateWarningCode.REMOVED_ELEMENT,
                        HtmlTemplateWarningCode.REMOVED_URL);
        assertThat(result.saveable()).isTrue();
    }

    @Test
    void previewRefusesTooManySampleRowsAndBadInput() {
        HtmlSampleData four = new HtmlSampleData(null, null, null, null, List.of(new HtmlSampleData.Column("a", "A")),
                Collections.nCopies(4, Map.of("a", "1")), null, null, null);

        assertThatThrownBy(() -> service.preview(new HtmlPreviewCommand("<p>x</p>", null, null, null, null, null, four)))
                .isInstanceOf(HtmlTemplateValidationException.class)
                .satisfies(ex -> assertThat(((HtmlTemplateValidationException) ex).getFieldErrors())
                        .extracting(HtmlTemplateFieldError::field).containsExactly("sampleData.rows"));
        assertThatThrownBy(() -> service.preview(new HtmlPreviewCommand(null, null, "UPSIDE", null, null, null, null)))
                .isInstanceOf(HtmlTemplateValidationException.class);
    }

    @Test
    void rendersAReportRunToTheOutputStream() throws IOException {
        TemplateConfig template = new TemplateConfig();
        template.setTemplateCode("RIDES_HTML_1");
        template.setProductName("RIDES");
        template.setPaperSize("nonsense");
        template.setHtmlBody("<h1>{{reportName}}</h1>{{#rows}}<p>{{#cells}}{{.}} {{/cells}}</p>{{/rows}}<p>{{totalCount}} rows</p>");
        ReportSpec spec = new ReportSpec();
        spec.setReportCode("R1");
        spec.setOutputFileName("Weekly");
        spec.setHeaderColumns(List.of("city"));
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        service.renderReport(template, List.<Map<String, Object>>of(Map.of("city", "హైదరాబాద్"), Map.of("city", "Pune"))
                .iterator(), spec, out);

        assertThat(text(out.toByteArray())).contains("Weekly", "హైదరాబాద్", "Pune", "2 rows");
    }

    @Test
    void reportRunsAboveTheRowLimitFailWithAClearMessage() {
        TemplateConfig template = new TemplateConfig();
        template.setHtmlBody("<p>{{rowCount}}</p>");
        ReportSpec spec = new ReportSpec();
        spec.setHeaderColumns(List.of("a"));

        assertThatThrownBy(() -> service.renderReport(template, Collections.nCopies(6, Map.<String, Object>of("a", 1))
                .iterator(), spec, new ByteArrayOutputStream()))
                .isInstanceOf(HtmlTemplateLimitException.class).hasMessageContaining("at most 5 rows per PDF");
    }

    @Test
    void anOutputFailureIsReported() {
        TemplateConfig template = new TemplateConfig();
        template.setHtmlBody("<p>x</p>");
        ReportSpec spec = new ReportSpec();
        OutputStream broken = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                throw new IOException("disk full");
            }
        };

        assertThatThrownBy(() -> service.renderReport(template, null, spec, broken)).isInstanceOf(UncheckedIOException.class);
    }

    @Test
    void guideListsStarterVariablesFontsAndLimits() {
        HtmlTemplateGuide guide = service.guide();

        assertThat(guide.starterHtml()).isEqualTo(starter);
        assertThat(guide.variables()).extracting(v -> v.name()).contains("reportName", "rows", "cells", "fields", ".");
        assertThat(guide.fontFamilies()).contains("Noto Sans Telugu", "Noto Sans Arabic");
        assertThat(guide.paperSizes()).contains("A4");
        assertThat(guide.maxRows()).isEqualTo(5);
    }
}
