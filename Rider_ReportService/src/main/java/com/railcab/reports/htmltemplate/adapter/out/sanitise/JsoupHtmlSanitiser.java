package com.railcab.reports.htmltemplate.adapter.out.sanitise;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.DataNode;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.ParseError;
import org.jsoup.parser.Parser;

import com.railcab.reports.htmltemplate.domain.DataUriPolicy;
import com.railcab.reports.htmltemplate.domain.HtmlSanitiser;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateWarningCode;
import com.railcab.reports.htmltemplate.domain.SanitisedHtml;

/**
 * {@link HtmlSanitiser} on jsoup's HTML5 parser (an HTML parser, not an XML one, so there are no entities or DTDs to
 * expand: XXE cannot happen). Keeps an allow-list of layout elements; removes dangerous elements with their content,
 * unwraps unknown ones, strips event handlers, script schemes and every URL except in-page anchors and allowed data:
 * images, and sanitises CSS through {@link CssSanitiser}.
 */
public class JsoupHtmlSanitiser implements HtmlSanitiser {

    private final DataUriPolicy dataUriPolicy;
    private final CssSanitiser cssSanitiser;

    /** @param dataUriPolicy which data: images may stay */
    public JsoupHtmlSanitiser(DataUriPolicy dataUriPolicy) {
        this.dataUriPolicy = dataUriPolicy;
        this.cssSanitiser = new CssSanitiser(dataUriPolicy);
    }

    @Override
    public SanitisedHtml sanitise(String html) {
        Parser parser = Parser.htmlParser().setTrackErrors(SanitiserPolicy.MAX_PARSE_ISSUES);
        Document document = Jsoup.parse(html == null ? "" : html, "", parser);
        FindingCollector findings = new FindingCollector();
        for (ParseError error : parser.getErrors()) {
            findings.add(HtmlTemplateWarningCode.HTML_PARSE_ISSUE, "The HTML parser repaired the markup here.",
                    error.getErrorMessage());
        }
        for (Element element : new ArrayList<>(document.getAllElements())) {
            if (element != document && element.ownerDocument() == null) {
                continue; // inside an element removed earlier
            }
            cleanElement(element, findings);
        }
        document.outputSettings().prettyPrint(false).charset(StandardCharsets.UTF_8)
                .syntax(Document.OutputSettings.Syntax.html);
        return new SanitisedHtml(document.outerHtml(), findings.asList());
    }

    private void cleanElement(Element element, FindingCollector findings) {
        String tag = element.normalName();
        if (SanitiserPolicy.REMOVE_WITH_CONTENT.contains(tag) || isRefreshMeta(element)) {
            findings.add(HtmlTemplateWarningCode.REMOVED_ELEMENT,
                    "This element is not allowed in a report template and was removed with its content.", "<" + tag + ">");
            element.remove();
            return;
        }
        cleanAttributes(element, findings);
        if (SanitiserPolicy.STYLE_ELEMENT.equals(tag)) {
            String css = cssSanitiser.sanitise(element.data(), findings);
            element.empty();
            element.appendChild(new DataNode(css));
        }
        if (!SanitiserPolicy.ALLOWED.contains(tag)) {
            findings.add(HtmlTemplateWarningCode.UNWRAPPED_ELEMENT,
                    "This element is not supported and was replaced by its content.", "<" + tag + ">");
            element.unwrap();
        }
    }

    private static boolean isRefreshMeta(Element element) {
        return SanitiserPolicy.META.equals(element.normalName()) && element.hasAttr(SanitiserPolicy.HTTP_EQUIV);
    }

    private void cleanAttributes(Element element, FindingCollector findings) {
        List<String> remove = new ArrayList<>();
        for (Attribute attribute : element.attributes()) {
            String name = attribute.getKey().toLowerCase(Locale.ROOT);
            String value = attribute.getValue();
            if (name.startsWith(SanitiserPolicy.EVENT_HANDLER_PREFIX)) {
                findings.add(HtmlTemplateWarningCode.REMOVED_ATTRIBUTE,
                        "Event-handler attributes are not allowed and were removed.", name);
                remove.add(attribute.getKey());
            } else if (SanitiserPolicy.URL_ATTRIBUTES.contains(name)) {
                if (!urlAllowed(element.normalName(), name, value, findings)) {
                    remove.add(attribute.getKey());
                }
            } else if (SanitiserPolicy.STYLE_ATTRIBUTE.equals(name)) {
                attribute.setValue(cssSanitiser.sanitise(value, findings));
            } else if (hasScriptScheme(value)) {
                findings.add(HtmlTemplateWarningCode.REMOVED_URL,
                        "A script URL was removed.", name);
                remove.add(attribute.getKey());
            }
        }
        remove.forEach(element::removeAttr);
    }

    private boolean urlAllowed(String tag, String attribute, String value, FindingCollector findings) {
        String trimmed = value == null ? "" : value.trim();
        if (SanitiserPolicy.A.equals(tag) && SanitiserPolicy.HREF.equals(attribute)
                && trimmed.startsWith(SanitiserPolicy.FRAGMENT_PREFIX) && !hasScriptScheme(trimmed)) {
            return true;
        }
        if (SanitiserPolicy.IMG.equals(tag) && SanitiserPolicy.SRC.equals(attribute)) {
            DataUriPolicy.Verdict verdict = dataUriPolicy.judge(trimmed);
            if (verdict == DataUriPolicy.Verdict.ALLOWED) {
                return true;
            }
            if (verdict != DataUriPolicy.Verdict.NOT_DATA) {
                findings.add(HtmlTemplateWarningCode.REMOVED_DATA_URI,
                        "The embedded image is too large or not a PNG, JPEG or GIF; it was removed.", trimmed);
                return false;
            }
        }
        findings.add(HtmlTemplateWarningCode.REMOVED_URL,
                "Templates cannot link to or load anything outside the document; this reference was removed.",
                attribute + "=" + trimmed);
        return false;
    }

    private static boolean hasScriptScheme(String value) {
        return value != null
                && SanitiserPolicy.SCRIPT_SCHEME.matcher(SanitiserPolicy.INVISIBLE.matcher(value).replaceAll("")).find();
    }
}
