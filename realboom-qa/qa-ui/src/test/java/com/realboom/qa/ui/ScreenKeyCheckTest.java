package com.realboom.qa.ui;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ScreenKeyCheckTest {
    @Test
    void findsAnUntranslatedKey() {
        assertThat(ScreenInspector.rawTranslationKey("Welcome\nnav.items.today\nDone")).isEqualTo("nav.items.today");
        assertThat(ScreenInspector.rawTranslationKey("Total accessManagement.roles.title here")).isEqualTo("accessManagement.roles.title");
    }

    @Test
    void ignoresAddressesNumbersAndOrdinaryText() {
        assertThat(ScreenInspector.rawTranslationKey("mail admin@realboom.com or see www.example.com")).isNull();
        assertThat(ScreenInspector.rawTranslationKey("Version 1.2.3 costs 1,234.50. e.g. fine. https://ops.host.testing.in/#/")).isNull();
        assertThat(ScreenInspector.rawTranslationKey("report.final.pdf")).isNull();
        assertThat(ScreenInspector.rawTranslationKey("Today: 26.10.2026 and Dr. Rao.")).isNull();
        // API data shown on a screen, such as a stored failure message, is not an untranslated key
        assertThat(ScreenInspector.rawTranslationKey("java.lang.AssertionError: expected 401 but was 200")).isNull();
        assertThat(ScreenInspector.rawTranslationKey("at org.springframework.web.client.HttpClientErrorException")).isNull();
        assertThat(ScreenInspector.rawTranslationKey("but nav.items.today java.lang.Error")).isEqualTo("nav.items.today");
    }
}
