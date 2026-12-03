package com.railcab.reports.htmltemplate.domain;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Reads the Mustache tags of a template without running it and checks them against the data model
 * ({@link HtmlTemplateVariables}): sections must be balanced, unsupported tags (delimiter changes, partials,
 * inheritance) are refused, and every placeholder that the model does not have is reported (it would render empty).
 *
 * <p>Mustache looks a name up in the current section's item first and then in every enclosing level, so a name is
 * known when any open level has it. Pure and stateless.
 */
public final class PlaceholderScanner {

    private static final String OPEN = "{{";
    private static final String CLOSE = "}}";
    private static final String TRIPLE_OPEN = "{{{";
    private static final String TRIPLE_CLOSE = "}}}";

    private PlaceholderScanner() {
    }

    /** One open level: the section name and what names it offers ({@code null} scope = same as its parent). */
    private record Frame(String name, PlaceholderScope scope, boolean dynamic) {
    }

    /**
     * @param template       the template text
     * @param knownFieldKeys keys that exist under a row's {@code fields} (columns and custom fields), or {@code null}
     *                       when they are not known (then {@code fields.x} is not checked)
     * @return unknown placeholders and unescaped placeholders, each reported once, in order of appearance
     * @throws HtmlTemplateValidationException on a syntax error or an unsupported tag
     */
    public static List<HtmlTemplateWarning> scan(String template, Set<String> knownFieldKeys) {
        Set<HtmlTemplateWarning> warnings = new LinkedHashSet<>();
        Deque<Frame> stack = new ArrayDeque<>();
        stack.push(new Frame(null, HtmlTemplateVariables.ROOT_SCOPE, false));
        String text = template == null ? "" : template;
        int index = 0;
        while (true) {
            int open = text.indexOf(OPEN, index);
            if (open < 0) {
                break;
            }
            boolean triple = text.startsWith(TRIPLE_OPEN, open);
            int contentStart = open + (triple ? TRIPLE_OPEN.length() : OPEN.length());
            int close = text.indexOf(triple ? TRIPLE_CLOSE : CLOSE, contentStart);
            if (close < 0) {
                throw syntax(HtmlTemplateConstants.MSG_UNTERMINATED_TAG, text, open);
            }
            index = close + (triple ? TRIPLE_CLOSE.length() : CLOSE.length());
            String content = text.substring(contentStart, close).trim();
            if (triple) {
                variable(content, true, stack, knownFieldKeys, warnings);
                continue;
            }
            handleTag(content, text, open, stack, knownFieldKeys, warnings);
        }
        if (stack.size() > 1) {
            throw syntax(String.format(HtmlTemplateConstants.MSG_UNCLOSED_SECTION, stack.peek().name()), text,
                    text.length());
        }
        return new ArrayList<>(warnings);
    }

    private static void handleTag(String content, String text, int position, Deque<Frame> stack,
            Set<String> knownFieldKeys, Set<HtmlTemplateWarning> warnings) {
        char sigil = content.isEmpty() ? ' ' : content.charAt(0);
        String name = content.length() > 1 ? content.substring(1).trim() : "";
        switch (sigil) {
            case '!' -> {
                // comment
            }
            case '=' -> throw syntax(HtmlTemplateConstants.MSG_SET_DELIMITER, text, position);
            case '>', '<', '$' -> throw syntax(HtmlTemplateConstants.MSG_PARTIAL, text, position);
            case '#', '^' -> stack.push(openSection(name, stack, knownFieldKeys, warnings));
            case '/' -> closeSection(name, text, position, stack);
            case '&' -> variable(name, true, stack, knownFieldKeys, warnings);
            default -> variable(content, false, stack, knownFieldKeys, warnings);
        }
    }

    private static Frame openSection(String name, Deque<Frame> stack, Set<String> knownFieldKeys,
            Set<HtmlTemplateWarning> warnings) {
        check(name, stack, knownFieldKeys, warnings);
        if (inDynamicFrame(stack)) {
            return new Frame(name, null, true);
        }
        for (Frame frame : stack) {
            PlaceholderScope scope = frame.scope();
            if (scope == null) {
                continue;
            }
            if (scope.lists().containsKey(name)) {
                return new Frame(name, scope.lists().get(name), false);
            }
            if (scope.dynamicMaps().contains(name)) {
                return new Frame(name, null, true);
            }
            if (scope.names().contains(name)) {
                break;
            }
        }
        return new Frame(name, null, false);
    }

    private static void closeSection(String name, String text, int position, Deque<Frame> stack) {
        Frame top = stack.peek();
        if (stack.size() == 1 || top == null || !name.equals(top.name())) {
            String open = stack.size() == 1 || top == null ? "none" : top.name();
            throw syntax(String.format(HtmlTemplateConstants.MSG_UNEXPECTED_CLOSE, name, open), text, position);
        }
        stack.pop();
    }

    private static void variable(String name, boolean unescaped, Deque<Frame> stack, Set<String> knownFieldKeys,
            Set<HtmlTemplateWarning> warnings) {
        if (unescaped) {
            warnings.add(new HtmlTemplateWarning(HtmlTemplateWarningCode.UNESCAPED_PLACEHOLDER,
                    "This placeholder prints its value without HTML escaping; the result is still sanitised.", name));
        }
        check(name, stack, knownFieldKeys, warnings);
    }

    private static void check(String name, Deque<Frame> stack, Set<String> knownFieldKeys,
            Set<HtmlTemplateWarning> warnings) {
        if (name.isEmpty() || HtmlTemplateVariables.BUILT_IN_NAMES.contains(name) || inDynamicFrame(stack)) {
            return;
        }
        int dot = name.indexOf('.');
        String first = dot < 0 ? name : name.substring(0, dot);
        String rest = dot < 0 ? null : name.substring(dot + 1);
        Iterator<Frame> frames = stack.iterator();
        while (frames.hasNext()) {
            PlaceholderScope scope = frames.next().scope();
            if (scope == null || !scope.names().contains(first)) {
                continue;
            }
            if (rest != null && scope.dynamicMaps().contains(first) && knownFieldKeys != null
                    && !knownFieldKeys.contains(rest)) {
                warnings.add(new HtmlTemplateWarning(HtmlTemplateWarningCode.UNKNOWN_FIELD,
                        "No column or custom field has this key; it renders empty.", name));
            }
            return;
        }
        warnings.add(new HtmlTemplateWarning(HtmlTemplateWarningCode.UNKNOWN_PLACEHOLDER,
                "This placeholder is not part of the data model; it renders empty.", name));
    }

    private static boolean inDynamicFrame(Deque<Frame> stack) {
        for (Frame frame : stack) {
            if (frame.dynamic()) {
                return true;
            }
        }
        return false;
    }

    private static HtmlTemplateValidationException syntax(String message, String text, int position) {
        int line = 1;
        int end = Math.min(position, text.length());
        for (int i = 0; i < end; i++) {
            if (text.charAt(i) == '\n') {
                line++;
            }
        }
        return HtmlTemplateValidationException.of(HtmlTemplateConstants.FIELD_HTML_BODY,
                String.format(HtmlTemplateConstants.MSG_SYNTAX, message + " (line " + line + ")"));
    }
}
