package com.railcab.reports.htmltemplate.adapter.out.mustache;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.railcab.reports.htmltemplate.domain.HtmlTemplateConstants;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateValidationException;
import com.railcab.reports.htmltemplate.domain.TemplateFiller;
import com.samskivert.mustache.BasicCollector;
import com.samskivert.mustache.Mustache;
import com.samskivert.mustache.MustacheException;
import com.samskivert.mustache.Template;

/**
 * {@link TemplateFiller} on JMustache, configured so a template can never reach code:
 * <ul>
 * <li>a reflection-free collector: values are looked up only in maps and lists, never through methods or fields of
 * Java objects (no {@code {{class.classLoader}}} tricks);</li>
 * <li>no template loader: partials cannot read files or resources;</li>
 * <li>HTML escaping on; missing names render as an empty string instead of failing.</li>
 * </ul>
 * The compiler is immutable and thread-safe.
 */
public class JMustacheTemplateFiller implements TemplateFiller {

    private final Mustache.Compiler compiler = Mustache.compiler()
            .escapeHTML(true)
            .defaultValue("")
            .emptyStringIsFalse(true)
            .strictSections(false)
            .withCollector(new MapsAndListsOnlyCollector())
            .withLoader(name -> {
                throw new IllegalStateException(HtmlTemplateConstants.MSG_PARTIAL);
            });

    @Override
    public void compile(String template) {
        compileOrThrow(template);
    }

    @Override
    public String fill(String template, Map<String, Object> model) {
        Template compiled = compileOrThrow(template);
        try {
            return compiled.execute(model);
        } catch (MustacheException | IllegalStateException ex) {
            throw HtmlTemplateValidationException.of(HtmlTemplateConstants.FIELD_HTML_BODY,
                    String.format(HtmlTemplateConstants.MSG_SYNTAX, ex.getMessage()));
        }
    }

    private Template compileOrThrow(String template) {
        try {
            return compiler.compile(template == null ? "" : template);
        } catch (MustacheException | IllegalStateException ex) {
            throw HtmlTemplateValidationException.of(HtmlTemplateConstants.FIELD_HTML_BODY,
                    String.format(HtmlTemplateConstants.MSG_SYNTAX, ex.getMessage()));
        }
    }

    /** JMustache's reflection-free collector: values come from maps, lists, iterators and arrays only. */
    static final class MapsAndListsOnlyCollector extends BasicCollector {
        @Override
        public <K, V> Map<K, V> createFetcherCache() {
            return new ConcurrentHashMap<>();
        }
    }
}
