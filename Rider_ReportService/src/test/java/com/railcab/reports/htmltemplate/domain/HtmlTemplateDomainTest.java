package com.railcab.reports.htmltemplate.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Base64;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Small domain types: data-URI policy, page setup, fingerprints, findings and exceptions. */
class HtmlTemplateDomainTest {

    private static final String PNG_1PX = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";

    @Test
    void dataUriPolicyAllowsSmallRasterImagesOnly() {
        DataUriPolicy policy = new DataUriPolicy(1024);

        assertThat(policy.judge("data:image/png;base64," + PNG_1PX)).isEqualTo(DataUriPolicy.Verdict.ALLOWED);
        assertThat(policy.judge(" DATA:image/JPEG;base64,/9j/4AAQ ")).isEqualTo(DataUriPolicy.Verdict.ALLOWED);
        assertThat(policy.judge("data:image/svg+xml;base64,PHN2Zz4=")).isEqualTo(DataUriPolicy.Verdict.NOT_ALLOWED_DATA);
        assertThat(policy.judge("data:text/html,<script>")).isEqualTo(DataUriPolicy.Verdict.NOT_ALLOWED_DATA);
        assertThat(policy.judge("https://example.org/a.png")).isEqualTo(DataUriPolicy.Verdict.NOT_DATA);
        assertThat(policy.judge("file:///etc/passwd")).isEqualTo(DataUriPolicy.Verdict.NOT_DATA);
        assertThat(policy.judge(null)).isEqualTo(DataUriPolicy.Verdict.NOT_DATA);
        String big = Base64.getEncoder().encodeToString(new byte[2048]);
        assertThat(policy.judge("data:image/gif;base64," + big)).isEqualTo(DataUriPolicy.Verdict.TOO_LARGE);
        assertThat(policy.isAllowed("data:image/gif;base64," + big)).isFalse();
    }

    @Test
    void pageSetupDefaultsNormalisesAndValidates() {
        assertThat(PageSetup.of(null, " ")).isEqualTo(PageSetup.DEFAULT);
        PageSetup landscape = PageSetup.of("letter", "landscape");
        assertThat(landscape.validate()).isNull();
        assertThat(landscape.cssSize()).isEqualTo("LETTER landscape");
        assertThat(PageSetup.of("B5", null).validate().field()).isEqualTo("paperSize");
        assertThat(PageSetup.of("A4", "diagonal").validate().field()).isEqualTo("orientation");
    }

    @Test
    void fingerprintsAreStable() {
        assertThat(HtmlBodyFingerprints.sha256Hex("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assertThat(HtmlBodyFingerprints.utf8Bytes("अ")).isEqualTo(3);
        assertThat(HtmlBodyFingerprints.sha256Hex(null)).isNull();
        assertThat(HtmlBodyFingerprints.utf8Bytes(null)).isZero();
    }

    @Test
    void findingsAndExceptionsCarryTheirData() {
        HtmlTemplateWarning removed = new HtmlTemplateWarning(HtmlTemplateWarningCode.REMOVED_ELEMENT, "m", "<script>");
        HtmlTemplateWarning info = new HtmlTemplateWarning(HtmlTemplateWarningCode.UNKNOWN_PLACEHOLDER, "m", null);
        assertThat(removed.isRemoval()).isTrue();
        assertThat(info.isRemoval()).isFalse();
        assertThat(removed.asLine()).isEqualTo("REMOVED_ELEMENT: <script>");
        assertThat(info.asLine()).isEqualTo("UNKNOWN_PLACEHOLDER");
        assertThat(new SanitisedHtml("x", List.of(removed, info)).removals()).containsExactly(removed);
        assertThat(new SanitisedHtml("x", null).findings()).isEmpty();

        HtmlTemplateValidationException empty = new HtmlTemplateValidationException(null, null);
        assertThat(empty).hasMessage(HtmlTemplateConstants.MSG_VALIDATION_SUMMARY);
        assertThat(empty.getFieldErrors()).isEmpty();
        assertThat(empty.getRemoved()).isEmpty();
        HtmlTemplateLimitException limit = new HtmlTemplateLimitException(HtmlTemplateLimitException.Limit.PAGES, 3, "x");
        assertThat(limit.getLimit()).isEqualTo(HtmlTemplateLimitException.Limit.PAGES);
        assertThat(limit.getAllowed()).isEqualTo(3);
        assertThat(new HtmlTemplateRenderException("x", null).isBusy()).isFalse();
        assertThat(new HtmlTemplateRenderException("x", null, true).isBusy()).isTrue();
        assertThat(BundledFontFamilies.cssFamilyList()).startsWith("'Noto Sans', 'Noto Sans Devanagari'")
                .contains("'Noto Sans Arabic'");
    }
}
