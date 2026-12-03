package com.railcab.reports.htmltemplate.application;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.htmltemplate.domain.BundledFontFamilies;
import com.railcab.reports.htmltemplate.domain.HtmlBodyFingerprints;
import com.railcab.reports.htmltemplate.domain.HtmlPdfRenderer;
import com.railcab.reports.htmltemplate.domain.HtmlSanitiser;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateConstants;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateFieldError;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateLimits;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateValidationException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateVariables;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateWarning;
import com.railcab.reports.htmltemplate.domain.PageSetup;
import com.railcab.reports.htmltemplate.domain.PlaceholderScanner;
import com.railcab.reports.htmltemplate.domain.RenderExecutor;
import com.railcab.reports.htmltemplate.domain.RenderedPdf;
import com.railcab.reports.htmltemplate.domain.SanitisedHtml;
import com.railcab.reports.htmltemplate.domain.TemplateFiller;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;

import lombok.extern.slf4j.Slf4j;

/**
 * Use cases of HTML report templates.
 *
 * <ul>
 * <li>{@link #checkForSave}: the gate for create and update. Refuses a body that is missing, too large, not for PDF,
 * has a placeholder syntax error or contains anything the sanitiser would remove (the author is told what), and returns
 * the body's hash, size and non-blocking warnings. The body is stored exactly as written; it is never re-serialised.</li>
 * <li>{@link #preview}: fills the template with sample (or built-in) data and renders it, returning the PDF and every
 * finding, without refusing on removals so the author can iterate.</li>
 * <li>{@link #renderReport}: renders a report run with a stored template.</li>
 * </ul>
 * Every render runs fill, then sanitise (so a value can never inject markup), then PDF rendering, inside the bounded
 * render executor with the configured time limit.
 */
@Slf4j
public class HtmlTemplateApplicationService {

    private final HtmlSanitiser sanitiser;
    private final TemplateFiller filler;
    private final HtmlPdfRenderer renderer;
    private final RenderExecutor executor;
    private final HtmlReportModelBuilder modelBuilder;
    private final HtmlTemplateLimits limits;
    private final String starterHtml;

    /** Wires the use cases to their ports. */
    public HtmlTemplateApplicationService(HtmlSanitiser sanitiser, TemplateFiller filler, HtmlPdfRenderer renderer,
            RenderExecutor executor, HtmlReportModelBuilder modelBuilder, HtmlTemplateLimits limits,
            String starterHtml) {
        this.sanitiser = sanitiser;
        this.filler = filler;
        this.renderer = renderer;
        this.executor = executor;
        this.modelBuilder = modelBuilder;
        this.limits = limits;
        this.starterHtml = starterHtml;
    }

    /** Fill + sanitise + render result. */
    private record RenderOutcome(RenderedPdf pdf, List<HtmlTemplateWarning> outputFindings) {
    }

    /**
     * Checks a template body before it is stored.
     *
     * @param htmlBody    the body
     * @param format      the template's output format ({@code null} is treated as PDF)
     * @param paperSize   optional paper size
     * @param orientation optional orientation
     * @return hash, size, warnings and normalised page setup
     * @throws HtmlTemplateValidationException when the template is not acceptable
     */
    public HtmlTemplateCheck checkForSave(String htmlBody, ReportFormatEnum format, String paperSize,
            String orientation) {
        List<HtmlTemplateFieldError> errors = new ArrayList<>();
        PageSetup pageSetup = PageSetup.of(paperSize, orientation);
        checkBodyAndPage(htmlBody, pageSetup, errors);
        if (format != null && format != ReportFormatEnum.PDF) {
            errors.add(new HtmlTemplateFieldError(HtmlTemplateConstants.FIELD_REPORT_FORMAT,
                    HtmlTemplateConstants.MSG_PDF_ONLY));
        }
        if (!errors.isEmpty()) {
            throw new HtmlTemplateValidationException(errors, List.of());
        }
        List<HtmlTemplateWarning> warnings = PlaceholderScanner.scan(htmlBody, null);
        filler.compile(htmlBody);
        List<HtmlTemplateWarning> removals = sanitiser.sanitise(htmlBody).removals();
        if (!removals.isEmpty()) {
            throw new HtmlTemplateValidationException(List.of(new HtmlTemplateFieldError(
                    HtmlTemplateConstants.FIELD_HTML_BODY,
                    String.format(HtmlTemplateConstants.MSG_FORBIDDEN_CONSTRUCTS, removals.size()))), removals);
        }
        return new HtmlTemplateCheck(HtmlBodyFingerprints.sha256Hex(htmlBody), HtmlBodyFingerprints.utf8Bytes(htmlBody),
                warnings, pageSetup);
    }

    /**
     * Renders a template that is being edited with sample data.
     *
     * @throws HtmlTemplateValidationException on a missing/too large body, bad page setup, too many sample rows or a
     *                                         placeholder syntax error
     */
    public HtmlPreviewResult preview(HtmlPreviewCommand command) {
        List<HtmlTemplateFieldError> errors = new ArrayList<>();
        PageSetup pageSetup = PageSetup.of(command.paperSize(), command.orientation());
        checkBodyAndPage(command.htmlBody(), pageSetup, errors);
        HtmlSampleData sample = command.sampleData();
        if (sample != null && sample.rows() != null && sample.rows().size() > limits.maxPreviewRows()) {
            errors.add(new HtmlTemplateFieldError(HtmlTemplateConstants.FIELD_SAMPLE_ROWS,
                    String.format(HtmlTemplateConstants.MSG_PREVIEW_ROW_LIMIT, limits.maxPreviewRows())));
        }
        if (!errors.isEmpty()) {
            throw new HtmlTemplateValidationException(errors, List.of());
        }
        boolean useBuiltIn = sample == null || sample.columns() == null || sample.columns().isEmpty();
        HtmlSampleData data = useBuiltIn ? null : sample;
        Set<HtmlTemplateWarning> warnings = new LinkedHashSet<>(
                PlaceholderScanner.scan(command.htmlBody(), modelBuilder.fieldKeysOf(data, command.productName())));
        List<HtmlTemplateWarning> templateRemovals = sanitiser.sanitise(command.htmlBody()).removals();
        // the sample-row count was checked above; the built-in sample is always rendered in full
        int rowCap = Math.max(limits.maxPreviewRows(), HtmlTemplateSamples.BUILT_IN.rows().size());
        Map<String, Object> model = modelBuilder.forPreview(data, command.productName(), command.templateName(),
                command.timeZone(), rowCap);
        RenderOutcome outcome = render(command.htmlBody(), model, pageSetup);
        warnings.addAll(templateRemovals);
        warnings.addAll(outcome.outputFindings());
        return new HtmlPreviewResult(outcome.pdf().bytes(), outcome.pdf().pageCount(), new ArrayList<>(warnings),
                templateRemovals.isEmpty());
    }

    /**
     * Renders a report run with a stored HTML template and writes the PDF.
     *
     * @param template the HTML template
     * @param rows     the report's rows
     * @param spec     the report configuration being run
     * @param out      where the PDF goes
     */
    public void renderReport(TemplateConfig template, Iterator<Map<String, Object>> rows, ReportSpec spec,
            OutputStream out) {
        Map<String, Object> model = modelBuilder.forReport(template, spec, rows, limits.maxRows());
        PageSetup pageSetup = PageSetup.of(template.getPaperSize(), template.getOrientation());
        if (pageSetup.validate() != null) {
            pageSetup = PageSetup.DEFAULT;
        }
        RenderOutcome outcome = render(template.getHtmlBody(), model, pageSetup);
        long removals = outcome.outputFindings().stream().filter(HtmlTemplateWarning::isRemoval).count();
        if (removals > 0) {
            log.warn("HTML template {} output needed {} sanitiser removal(s) during report {}",
                    template.getTemplateCode(), removals, spec.getReportCode());
        }
        try {
            out.write(outcome.pdf().bytes());
            out.flush();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        log.info("HTML template {} rendered report {}: {} page(s), {} row(s)", template.getTemplateCode(),
                spec.getReportCode(), outcome.pdf().pageCount(), model.get(HtmlTemplateVariables.ROW_COUNT));
    }

    /** @return the starter template, placeholder reference, fonts and limits for the editor */
    public HtmlTemplateGuide guide() {
        return new HtmlTemplateGuide(starterHtml, HtmlTemplateVariables.REFERENCE, BundledFontFamilies.FAMILIES,
                HtmlTemplateConstants.PAPER_SIZES, HtmlTemplateConstants.ORIENTATIONS, limits.maxBodyBytes(),
                limits.maxRows(), limits.maxPreviewRows(), limits.maxPages(), limits.maxDataUriBytes());
    }

    private RenderOutcome render(String htmlBody, Map<String, Object> model, PageSetup pageSetup) {
        return executor.run(() -> {
            String filled = filler.fill(htmlBody, model);
            SanitisedHtml sanitised = sanitiser.sanitise(filled);
            RenderedPdf pdf = renderer.render(sanitised.html(), pageSetup, limits.maxPages());
            return new RenderOutcome(pdf, sanitised.findings());
        }, limits.renderTimeout());
    }

    private void checkBodyAndPage(String htmlBody, PageSetup pageSetup, List<HtmlTemplateFieldError> errors) {
        if (htmlBody == null || htmlBody.isBlank()) {
            errors.add(new HtmlTemplateFieldError(HtmlTemplateConstants.FIELD_HTML_BODY,
                    HtmlTemplateConstants.MSG_BODY_REQUIRED));
        } else {
            int bytes = HtmlBodyFingerprints.utf8Bytes(htmlBody);
            if (bytes > limits.maxBodyBytes()) {
                errors.add(new HtmlTemplateFieldError(HtmlTemplateConstants.FIELD_HTML_BODY,
                        String.format(HtmlTemplateConstants.MSG_BODY_TOO_LARGE, bytes, limits.maxBodyBytes())));
            }
        }
        HtmlTemplateFieldError pageError = pageSetup.validate();
        if (pageError != null) {
            errors.add(pageError);
        }
    }
}
