package com.railcab.reports.htmltemplate.adapter.out.sanitise;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.railcab.reports.htmltemplate.domain.DataUriPolicy;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateWarningCode;

/**
 * Sanitises CSS text (a {@code <style>} element or a {@code style} attribute): removes {@code @import} and
 * {@code @font-face}, replaces every {@code url(...)} that is not an allowed data: image with {@code none}, and
 * neutralises {@code expression()}, {@code behavior}, {@code -moz-binding} and {@code image-set()}. A style sheet that
 * hides any of these behind CSS escape sequences is dropped entirely. The renderer refuses every external resource
 * anyway; this keeps the stored template honest and tells the author what would not work.
 */
final class CssSanitiser {

    private static final Pattern COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);
    private static final Pattern IMPORT = Pattern.compile("@import\\b[^;{}]*;?", Pattern.CASE_INSENSITIVE);
    private static final Pattern FONT_FACE = Pattern.compile("@font-face\\s*\\{[^}]*}",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern URL = Pattern.compile(
            "url\\(\\s*(?:\"([^\"]*)\"|'([^']*)'|([^)]*?))\\s*\\)", Pattern.CASE_INSENSITIVE);
    private static final Pattern EXPRESSION = Pattern.compile(
            "(expression|(?:-webkit-)?image-set)\\s*\\(", Pattern.CASE_INSENSITIVE);
    private static final Pattern BINDING = Pattern.compile("(behavior|-moz-binding)\\s*:", Pattern.CASE_INSENSITIVE);
    private static final Pattern SCRIPT_SCHEME = Pattern.compile("(javascript|vbscript)\\s*:", Pattern.CASE_INSENSITIVE);
    private static final Pattern FORBIDDEN = Pattern.compile(
            "@import|@font-face|url\\s*\\(|expression\\s*\\(|image-set\\s*\\(|behavior\\s*:|-moz-binding|javascript\\s*:|vbscript\\s*:",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern ESCAPE = Pattern.compile("\\\\([0-9a-fA-F]{1,6})\\s?|\\\\(.)", Pattern.DOTALL);

    private static final String NONE = "none";
    private static final String NEUTRALISED_FUNCTION = "invalid(";
    private static final String NEUTRALISED_PROPERTY = "x-removed:";

    private final DataUriPolicy dataUriPolicy;

    CssSanitiser(DataUriPolicy dataUriPolicy) {
        this.dataUriPolicy = dataUriPolicy;
    }

    /**
     * @param css      CSS text
     * @param findings where to report what was removed
     * @return the sanitised CSS (empty when the whole text had to be dropped)
     */
    String sanitise(String css, FindingCollector findings) {
        if (css == null || css.isEmpty()) {
            return css;
        }
        String text = COMMENT.matcher(css).replaceAll("");
        if (text.indexOf('\\') >= 0 && count(FORBIDDEN, decodeEscapes(text)) > count(FORBIDDEN, text)) {
            findings.add(HtmlTemplateWarningCode.REMOVED_OBFUSCATED_CSS,
                    "CSS escape sequences hid a forbidden construct; the whole style was removed.", text);
            return "";
        }
        text = removeAll(IMPORT, text, HtmlTemplateWarningCode.REMOVED_CSS_IMPORT,
                "CSS @import was removed; templates cannot load other style sheets.", findings);
        text = removeAll(FONT_FACE, text, HtmlTemplateWarningCode.REMOVED_FONT_FACE,
                "CSS @font-face was removed; use the provided font families.", findings);
        text = replaceUrls(text, findings);
        text = neutralise(EXPRESSION, text, NEUTRALISED_FUNCTION, findings);
        text = neutralise(BINDING, text, NEUTRALISED_PROPERTY, findings);
        text = neutralise(SCRIPT_SCHEME, text, NEUTRALISED_PROPERTY, findings);
        return text;
    }

    private String replaceUrls(String text, FindingCollector findings) {
        Matcher matcher = URL.matcher(text);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String value = firstNonNull(matcher.group(1), matcher.group(2), matcher.group(3));
            DataUriPolicy.Verdict verdict = dataUriPolicy.judge(value);
            String replacement;
            if (verdict == DataUriPolicy.Verdict.ALLOWED) {
                replacement = "url(\"" + value.trim() + "\")";
            } else {
                replacement = NONE;
                if (verdict == DataUriPolicy.Verdict.NOT_DATA) {
                    findings.add(HtmlTemplateWarningCode.REMOVED_CSS_URL,
                            "CSS url() may only hold an embedded data: image; it was replaced by none.", value);
                } else {
                    findings.add(HtmlTemplateWarningCode.REMOVED_DATA_URI,
                            "The embedded image is too large or not a PNG, JPEG or GIF; it was removed.", value);
                }
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static String removeAll(Pattern pattern, String text, HtmlTemplateWarningCode code, String message,
            FindingCollector findings) {
        Matcher matcher = pattern.matcher(text);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            findings.add(code, message, matcher.group());
            matcher.appendReplacement(out, "");
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static String neutralise(Pattern pattern, String text, String replacement, FindingCollector findings) {
        Matcher matcher = pattern.matcher(text);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            findings.add(HtmlTemplateWarningCode.REMOVED_CSS_EXPRESSION,
                    "A CSS construct that can run code or bind behaviour was removed.", matcher.group());
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    /** Decodes CSS escapes ({@code \69} or {@code \i}) so hidden constructs can be detected. */
    static String decodeEscapes(String css) {
        Matcher matcher = ESCAPE.matcher(css);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String decoded;
            if (matcher.group(1) != null) {
                int codePoint = Integer.parseInt(matcher.group(1), 16);
                decoded = Character.isValidCodePoint(codePoint) && codePoint != 0
                        ? new String(Character.toChars(codePoint)) : "�";
            } else {
                decoded = matcher.group(2);
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(decoded));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static int count(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        int n = 0;
        while (matcher.find()) {
            n++;
        }
        return n;
    }

    private static String firstNonNull(String a, String b, String c) {
        if (a != null) {
            return a;
        }
        return b != null ? b : c;
    }
}
