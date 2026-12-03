package com.railcab.reports.htmltemplate.adapter.out.sanitise;

import java.util.Set;
import java.util.regex.Pattern;

/** What the HTML sanitiser keeps and removes. */
final class SanitiserPolicy {

    /** Removed together with everything inside them: they run code, embed or fetch content, or take input. */
    static final Set<String> REMOVE_WITH_CONTENT = Set.of("script", "noscript", "iframe", "frame", "frameset",
            "object", "embed", "applet", "param", "link", "base", "form", "input", "button", "select", "option",
            "optgroup", "textarea", "datalist", "output", "keygen", "svg", "math", "audio", "video", "source", "track",
            "canvas", "portal", "template", "dialog", "slot", "xml", "image", "isindex", "bgsound", "plaintext",
            "picture", "map", "area");

    /** Layout and text elements that are kept as they are (attributes are still checked). */
    static final Set<String> ALLOWED = Set.of("#root", "html", "head", "body", "title", "style", "meta", "div", "span",
            "p", "br", "hr", "h1", "h2", "h3", "h4", "h5", "h6", "table", "thead", "tbody", "tfoot", "tr", "th", "td",
            "caption", "colgroup", "col", "ul", "ol", "li", "dl", "dt", "dd", "b", "strong", "i", "em", "u", "s",
            "strike", "small", "big", "sub", "sup", "mark", "code", "pre", "kbd", "samp", "var", "q", "cite",
            "blockquote", "img", "a", "header", "footer", "section", "article", "main", "nav", "aside", "figure",
            "figcaption", "address", "abbr", "bdi", "bdo", "label", "time", "wbr", "center", "font", "del", "ins",
            "dfn");

    /** Attributes that hold a URL; only {@code a href="#..."} and {@code img src="data:image/..."} survive. */
    static final Set<String> URL_ATTRIBUTES = Set.of("href", "src", "srcset", "action", "formaction", "background",
            "cite", "longdesc", "poster", "codebase", "data", "usemap", "lowsrc", "dynsrc", "manifest", "profile",
            "xlink:href", "ping", "archive", "classid", "srcdoc", "itemtype", "imagesrcset");

    static final String STYLE_ATTRIBUTE = "style";
    static final String EVENT_HANDLER_PREFIX = "on";
    static final String META = "meta";
    static final String HTTP_EQUIV = "http-equiv";
    static final String IMG = "img";
    static final String A = "a";
    static final String HREF = "href";
    static final String SRC = "src";
    static final String STYLE_ELEMENT = "style";
    static final String FRAGMENT_PREFIX = "#";

    /** A script-capable scheme anywhere in an attribute value, after removing whitespace and control characters. */
    static final Pattern SCRIPT_SCHEME = Pattern.compile("(?i)(javascript|vbscript|livescript|mocha):");
    static final Pattern INVISIBLE = Pattern.compile("[\\s\\p{Cntrl}]+");

    /** How many parser repairs are reported at most. */
    static final int MAX_PARSE_ISSUES = 10;

    private SanitiserPolicy() {
    }
}
