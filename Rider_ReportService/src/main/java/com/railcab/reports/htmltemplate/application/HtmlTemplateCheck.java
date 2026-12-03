package com.railcab.reports.htmltemplate.application;

import java.util.List;

import com.railcab.reports.htmltemplate.domain.HtmlTemplateWarning;
import com.railcab.reports.htmltemplate.domain.PageSetup;

/**
 * An HTML template body that passed the save checks.
 *
 * @param sha256    SHA-256 of the body
 * @param bytes     size of the body in UTF-8 bytes
 * @param warnings  non-blocking findings (unknown placeholders, unescaped placeholders)
 * @param pageSetup normalised paper size and orientation
 */
public record HtmlTemplateCheck(String sha256, int bytes, List<HtmlTemplateWarning> warnings, PageSetup pageSetup) {
}
