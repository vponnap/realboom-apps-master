package com.railcab.reports.htmltemplate.domain;

import java.util.List;

/**
 * Result of sanitising HTML.
 *
 * @param html     the sanitised HTML document
 * @param findings what was removed or repaired; empty when the input was already clean
 */
public record SanitisedHtml(String html, List<HtmlTemplateWarning> findings) {

    public SanitisedHtml {
        findings = findings == null ? List.of() : List.copyOf(findings);
    }

    /** @return the findings that mean something was removed */
    public List<HtmlTemplateWarning> removals() {
        return findings.stream().filter(HtmlTemplateWarning::isRemoval).toList();
    }
}
