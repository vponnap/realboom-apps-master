package com.railcab.reports.htmltemplate.domain;

import java.util.Map;

/**
 * Port: fills a logic-less template with a data model. Values are HTML-escaped unless the template asks otherwise;
 * names that are not in the model render empty; the template can never call code.
 */
public interface TemplateFiller {

    /**
     * Checks that the template compiles.
     *
     * @throws HtmlTemplateValidationException on a syntax error
     */
    void compile(String template);

    /**
     * @param template the template text
     * @param model    maps, lists and plain values only
     * @return the filled text
     * @throws HtmlTemplateValidationException on a syntax error
     */
    String fill(String template, Map<String, Object> model);
}
