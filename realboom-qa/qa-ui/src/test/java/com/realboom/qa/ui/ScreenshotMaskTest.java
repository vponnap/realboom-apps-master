package com.realboom.qa.ui;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The blur rules that keep personal data out of live screenshots. */
class ScreenshotMaskTest {

    @AfterEach
    void reset() {
        System.clearProperty("qa.env");
    }

    @Test
    void liveIsMaskedByDefaultAndOtherEnvironmentsAreNot() {
        System.setProperty("qa.env", "live");
        assertThat(ScreenshotMask.enabled()).isTrue();

        System.setProperty("qa.env", "qa");
        assertThat(ScreenshotMask.enabled()).isFalse();
    }

    @Test
    void theDefaultRulesBlurCellsAndTypedValuesButNotPasswordDots() {
        assertThat(ScreenshotMask.css()).contains("td", "mat-chip", "[data-pii]", "blur(8px)", ":not([type=password])");
    }

    @Test
    void theScriptReplacesItsOwnStyleElementInsteadOfAddingMore() {
        assertThat(ScreenshotMask.script()).contains(ScreenshotMask.STYLE_ID).contains("getElementById").contains("arguments[0]");
    }
}
