package com.railcab.reports.htmltemplate.adapter.out.mustache;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.railcab.reports.htmltemplate.domain.HtmlTemplateValidationException;

class JMustacheTemplateFillerTest {

    private final JMustacheTemplateFiller filler = new JMustacheTemplateFiller();

    @Test
    void valuesAreHtmlEscapedByDefault() {
        String out = filler.fill("<td>{{v}}</td><td title=\"{{v}}\">x</td>",
                Map.of("v", "<script>alert('x')</script> & \"q\""));

        assertThat(out).doesNotContain("<script>")
                .contains("&lt;script&gt;alert(&#39;x&#39;)&lt;/script&gt; &amp; &quot;q&quot;");
    }

    @Test
    void tripleBracesPrintTheRawValue() {
        assertThat(filler.fill("{{{v}}}", Map.of("v", "<b>x</b>"))).isEqualTo("<b>x</b>");
    }

    @Test
    void loopsOverRowsAndCellsWithNestedLookups() {
        Map<String, Object> row1 = new LinkedHashMap<>();
        row1.put("number", 1);
        row1.put("even", false);
        row1.put("cells", List.of("a", "b"));
        row1.put("fields", Map.of("amount", "10.00"));
        Map<String, Object> row2 = new LinkedHashMap<>();
        row2.put("number", 2);
        row2.put("even", true);
        row2.put("cells", List.of("c", "d"));
        row2.put("fields", Map.of("amount", "20.00"));
        Map<String, Object> model = Map.of("rows", List.of(row1, row2), "reportName", "R", "hasRows", true);

        String out = filler.fill("{{#rows}}<tr class=\"{{#even}}s{{/even}}\"><td>{{number}}</td>"
                + "{{#cells}}<td>{{.}}</td>{{/cells}}<td>{{fields.amount}}</td><td>{{reportName}}</td></tr>{{/rows}}"
                + "{{^hasRows}}none{{/hasRows}}", model);

        assertThat(out).isEqualTo("<tr class=\"\"><td>1</td><td>a</td><td>b</td><td>10.00</td><td>R</td></tr>"
                + "<tr class=\"s\"><td>2</td><td>c</td><td>d</td><td>20.00</td><td>R</td></tr>");
    }

    @Test
    void missingAndNullPlaceholdersRenderEmpty() {
        Map<String, Object> model = new LinkedHashMap<>();
        model.put("nullValue", null);
        model.put("empty", "");

        assertThat(filler.fill("[{{missing}}][{{nullValue}}][{{a.b.c}}][{{#missing}}x{{/missing}}][{{#empty}}y{{/empty}}]",
                model)).isEqualTo("[][][][][]");
    }

    @Test
    void javaObjectsCannotBeIntrospected() {
        // Reflection-free collector: no methods or fields of Java objects are reachable from a template.
        String out = filler.fill("[{{value.class}}][{{value.bytes}}][{{#value}}{{class.name}}{{length}}{{/value}}]",
                Map.of("value", "secret"));

        assertThat(out).isEqualTo("[][][]");
    }

    @Test
    void partialsAreRefusedBecauseThereIsNoLoader() {
        assertThatThrownBy(() -> filler.fill("{{> /etc/passwd}}", Map.of()))
                .isInstanceOf(HtmlTemplateValidationException.class);
    }

    @Test
    void syntaxErrorsBecomeValidationErrors() {
        assertThatThrownBy(() -> filler.compile("{{#rows}}no end"))
                .isInstanceOf(HtmlTemplateValidationException.class).hasMessageContaining("Placeholder syntax error");
        assertThatThrownBy(() -> filler.fill("{{#a}}{{/b}}", Map.of()))
                .isInstanceOf(HtmlTemplateValidationException.class);
        assertThatCode(() -> filler.compile(null)).doesNotThrowAnyException();
    }
}
