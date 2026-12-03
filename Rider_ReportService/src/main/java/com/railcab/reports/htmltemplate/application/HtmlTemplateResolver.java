package com.railcab.reports.htmltemplate.application;

import java.util.Optional;

import org.springframework.util.StringUtils;

import com.railcab.reports.htmltemplate.domain.HtmlTemplateConstants;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateRenderException;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigRepository;

/**
 * Finds the HTML template a report run uses for its PDF, if any (lookups are organization-scoped by the store):
 * <ol>
 * <li>{@code htmlTemplateCode} set: that template, which must exist, not be deleted and be an HTML template (else the
 * run fails with a clear message rather than silently falling back to another layout);</li>
 * <li>otherwise, a {@code templateCode} that names an HTML template (configurations stored before
 * {@code htmlTemplateCode} was validated);</li>
 * <li>otherwise none: the code-built PDF is used exactly as before.</li>
 * </ol>
 */
public class HtmlTemplateResolver {

    private final TemplateConfigRepository templateConfigRepository;

    public HtmlTemplateResolver(TemplateConfigRepository templateConfigRepository) {
        this.templateConfigRepository = templateConfigRepository;
    }

    /**
     * @param spec the report configuration being run (may be {@code null})
     * @return the HTML template to render the PDF with, or empty for the code-built PDF
     * @throws HtmlTemplateRenderException when {@code htmlTemplateCode} names a missing or non-HTML template
     */
    public Optional<TemplateConfig> resolveForPdf(ReportSpec spec) {
        if (spec == null) {
            return Optional.empty();
        }
        if (StringUtils.hasText(spec.getHtmlTemplateCode())) {
            String code = spec.getHtmlTemplateCode().trim();
            TemplateConfig template = templateConfigRepository.findByTemplateCodeNotDeleted(code)
                    .orElseThrow(() -> new HtmlTemplateRenderException(
                            String.format(HtmlTemplateConstants.MSG_HTML_TEMPLATE_NOT_FOUND, code), null));
            if (!template.isHtmlTemplate()) {
                throw new HtmlTemplateRenderException(String.format(HtmlTemplateConstants.MSG_NOT_HTML, code), null);
            }
            return Optional.of(template);
        }
        if (StringUtils.hasText(spec.getTemplateCode())) {
            return templateConfigRepository.findByTemplateCode(spec.getTemplateCode())
                    .filter(TemplateConfig::isHtmlTemplate)
                    .filter(t -> !Boolean.TRUE.equals(t.getIsDeleted()));
        }
        return Optional.empty();
    }
}
