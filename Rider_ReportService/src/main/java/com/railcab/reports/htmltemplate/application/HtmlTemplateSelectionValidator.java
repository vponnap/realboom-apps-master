package com.railcab.reports.htmltemplate.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.util.StringUtils;

import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateConstants;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateFieldError;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateValidationException;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigRepository;

/**
 * Checks the template selection of report configurations when they are saved:
 * <ul>
 * <li>{@code htmlTemplateCode} must name an existing HTML template of the caller's organization, and the report must
 * have PDF output (an HTML template applies to PDF only);</li>
 * <li>{@code templateCode} must not name an HTML template (that slot is the style template, also used for Excel).</li>
 * </ul>
 * Specifications that do not use HTML templates are not affected.
 */
public class HtmlTemplateSelectionValidator {

    private final TemplateConfigRepository templateConfigRepository;

    public HtmlTemplateSelectionValidator(TemplateConfigRepository templateConfigRepository) {
        this.templateConfigRepository = templateConfigRepository;
    }

    /**
     * @param specs report specifications about to be saved (may be {@code null})
     * @throws HtmlTemplateValidationException listing every problem found
     */
    public void validate(List<ReportSpec> specs) {
        if (specs == null) {
            return;
        }
        List<HtmlTemplateFieldError> errors = new ArrayList<>();
        for (ReportSpec spec : specs) {
            if (spec != null) {
                validate(spec, errors);
            }
        }
        if (!errors.isEmpty()) {
            throw new HtmlTemplateValidationException(errors, List.of());
        }
    }

    private void validate(ReportSpec spec, List<HtmlTemplateFieldError> errors) {
        if (StringUtils.hasText(spec.getHtmlTemplateCode())) {
            String code = spec.getHtmlTemplateCode().trim();
            Optional<TemplateConfig> template = templateConfigRepository.findByTemplateCodeNotDeleted(code);
            if (template.isEmpty()) {
                errors.add(new HtmlTemplateFieldError(HtmlTemplateConstants.FIELD_HTML_TEMPLATE_CODE,
                        String.format(HtmlTemplateConstants.MSG_HTML_TEMPLATE_NOT_FOUND, code)));
            } else if (!template.get().isHtmlTemplate()) {
                errors.add(new HtmlTemplateFieldError(HtmlTemplateConstants.FIELD_HTML_TEMPLATE_CODE,
                        String.format(HtmlTemplateConstants.MSG_NOT_HTML, code)));
            }
            if (declaresFormats(spec) && !hasPdfOutput(spec)) {
                errors.add(new HtmlTemplateFieldError(HtmlTemplateConstants.FIELD_HTML_TEMPLATE_CODE,
                        HtmlTemplateConstants.MSG_HTML_TEMPLATE_NEEDS_PDF));
            }
        }
        if (StringUtils.hasText(spec.getTemplateCode())) {
            templateConfigRepository.findByTemplateCodeNotDeleted(spec.getTemplateCode())
                    .filter(TemplateConfig::isHtmlTemplate)
                    .ifPresent(t -> errors.add(new HtmlTemplateFieldError(HtmlTemplateConstants.FIELD_TEMPLATE_CODE,
                            String.format(HtmlTemplateConstants.MSG_HTML_TEMPLATE_CODE_IN_STYLE_SLOT,
                                    spec.getTemplateCode()))));
        }
    }

    private static boolean declaresFormats(ReportSpec spec) {
        return spec.getReportFormat() != null || (spec.getReportFormats() != null && !spec.getReportFormats().isEmpty());
    }

    private static boolean hasPdfOutput(ReportSpec spec) {
        return spec.getReportFormat() == ReportFormatEnum.PDF
                || (spec.getReportFormats() != null && spec.getReportFormats().contains(ReportFormatEnum.PDF));
    }
}
