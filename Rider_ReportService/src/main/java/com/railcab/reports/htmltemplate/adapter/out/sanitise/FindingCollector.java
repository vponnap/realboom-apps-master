package com.railcab.reports.htmltemplate.adapter.out.sanitise;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.railcab.reports.htmltemplate.domain.HtmlTemplateConstants;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateWarning;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateWarningCode;

/**
 * Collects sanitiser findings: each distinct finding once, details shortened, at most
 * {@link HtmlTemplateConstants#MAX_FINDINGS} kept. Not thread-safe; one per sanitise call.
 */
final class FindingCollector {

    private static final String ELLIPSIS = "...";

    private final Set<HtmlTemplateWarning> findings = new LinkedHashSet<>();

    void add(HtmlTemplateWarningCode code, String message, String detail) {
        if (findings.size() < HtmlTemplateConstants.MAX_FINDINGS) {
            findings.add(new HtmlTemplateWarning(code, message, shorten(detail)));
        }
    }

    List<HtmlTemplateWarning> asList() {
        return new ArrayList<>(findings);
    }

    /** Shortens a detail so a huge URL or data URI is never echoed back in full. */
    static String shorten(String detail) {
        if (detail == null) {
            return null;
        }
        String flat = detail.replaceAll("\\s+", " ").trim();
        return flat.length() <= HtmlTemplateConstants.MAX_DETAIL_LENGTH ? flat
                : flat.substring(0, HtmlTemplateConstants.MAX_DETAIL_LENGTH) + ELLIPSIS;
    }
}
