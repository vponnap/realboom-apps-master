package com.railcab.reports.htmltemplate.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class PlaceholderScannerTest {

    private static List<String> details(List<HtmlTemplateWarning> warnings, HtmlTemplateWarningCode code) {
        return warnings.stream().filter(w -> w.code() == code).map(HtmlTemplateWarning::detail).toList();
    }

    @Test
    void knownPlaceholdersAtEveryLevelProduceNoWarnings() {
        String template = "{{reportName}} {{generatedAt}} {{#columns}}{{label}}{{key}}{{number}}{{/columns}}"
                + "{{#rows}}{{number}}{{#even}}x{{/even}}{{#cells}}{{.}}{{/cells}}{{fields.amount}}{{reportName}}{{/rows}}"
                + "{{^hasRows}}none{{/hasRows}}{{#parameters}}{{name}}{{operator}}{{value}}{{/parameters}}"
                + "{{#customFields}}{{name}}{{label}}{{dataType}}{{/customFields}}{{! a comment }}{{totalAmount}}";

        assertThat(PlaceholderScanner.scan(template, null)).isEmpty();
    }

    @Test
    void unknownPlaceholdersAreReportedOnceAndNeverThrow() {
        List<HtmlTemplateWarning> warnings = PlaceholderScanner.scan(
                "{{nope}} {{nope}} {{#rows}}{{label}}{{/rows}} {{#mystery}}{{inner}}{{/mystery}}", null);

        assertThat(details(warnings, HtmlTemplateWarningCode.UNKNOWN_PLACEHOLDER))
                .containsExactly("nope", "label", "mystery", "inner");
        assertThat(warnings).allMatch(w -> !w.isRemoval());
    }

    @Test
    void rowScopeNamesAreUnknownOutsideRows() {
        assertThat(details(PlaceholderScanner.scan("{{cells}} {{fields.x}}", null),
                HtmlTemplateWarningCode.UNKNOWN_PLACEHOLDER)).containsExactly("cells", "fields.x");
    }

    @Test
    void fieldKeysAreCheckedOnlyWhenKnown() {
        String template = "{{#rows}}{{fields.amount}}{{fields.ghost}}{{/rows}}";

        assertThat(PlaceholderScanner.scan(template, null)).isEmpty();
        assertThat(details(PlaceholderScanner.scan(template, Set.of("amount")), HtmlTemplateWarningCode.UNKNOWN_FIELD))
                .containsExactly("fields.ghost");
    }

    @Test
    void anythingGoesInsideADynamicMapSection() {
        assertThat(PlaceholderScanner.scan("{{#rows}}{{#fields}}{{whatever}}{{/fields}}{{/rows}}", Set.of()))
                .isEmpty();
    }

    @Test
    void unescapedPlaceholdersAreFlagged() {
        List<HtmlTemplateWarning> warnings = PlaceholderScanner.scan("{{{reportName}}} {{& applicationName}}", null);

        assertThat(details(warnings, HtmlTemplateWarningCode.UNESCAPED_PLACEHOLDER))
                .containsExactly("reportName", "applicationName");
    }

    @Test
    void unclosedSectionIsASyntaxErrorWithTheLine() {
        assertThatThrownBy(() -> PlaceholderScanner.scan("a\nb\n{{#rows}}x", null))
                .isInstanceOf(HtmlTemplateValidationException.class)
                .hasMessageContaining("{{#rows}} is never closed");
    }

    @Test
    void mismatchedCloseIsASyntaxError() {
        assertThatThrownBy(() -> PlaceholderScanner.scan("{{#rows}}{{/columns}}", null))
                .isInstanceOf(HtmlTemplateValidationException.class)
                .hasMessageContaining("{{/columns}}").hasMessageContaining("line 1");
        assertThatThrownBy(() -> PlaceholderScanner.scan("{{/rows}}", null))
                .isInstanceOf(HtmlTemplateValidationException.class).hasMessageContaining("none");
    }

    @Test
    void delimiterChangesPartialsAndInheritanceAreRefused() {
        for (String template : List.of("{{=<% %>=}}", "{{> header}}", "{{< base}}", "{{$block}}x{{/block}}")) {
            assertThatThrownBy(() -> PlaceholderScanner.scan(template, null))
                    .isInstanceOf(HtmlTemplateValidationException.class)
                    .satisfies(ex -> assertThat(((HtmlTemplateValidationException) ex).getFieldErrors())
                            .extracting(HtmlTemplateFieldError::field).containsExactly("htmlBody"));
        }
    }

    @Test
    void unterminatedTagIsASyntaxError() {
        assertThatThrownBy(() -> PlaceholderScanner.scan("ok {{reportName", null))
                .isInstanceOf(HtmlTemplateValidationException.class).hasMessageContaining("not closed");
        assertThatThrownBy(() -> PlaceholderScanner.scan("{{{reportName}}", null))
                .isInstanceOf(HtmlTemplateValidationException.class);
    }

    @Test
    void nullOrPlainTextHasNoFindings() {
        assertThat(PlaceholderScanner.scan(null, null)).isEmpty();
        assertThat(PlaceholderScanner.scan("<p>no placeholders</p>", null)).isEmpty();
    }
}
