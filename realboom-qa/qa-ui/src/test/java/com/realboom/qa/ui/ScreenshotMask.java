package com.realboom.qa.ui;

import com.realboom.qa.core.Config;

/**
 * Hides personal data in the evidence screenshots. On the live environment the portal shows real customers, so table cells,
 * chips, list rows, form values and avatars are blurred before every screenshot. Other environments hold test data and are
 * left as they are. Settings (environment variable {@code QA_UI_MASK} / {@code QA_UI_MASK_CSS} or the env file):
 * {@code ui.mask=true|false} forces it on or off, {@code ui.mask.css} replaces the blur rules.
 */
public final class ScreenshotMask {
    static final String STYLE_ID = "qa-screenshot-mask";

    /** Cells, chips, list rows, typed values (but not buttons, checkboxes or password dots) and pictures of people. */
    static final String DEFAULT_CSS = "td, .mat-mdc-cell, .mat-cell, mat-chip, .mat-mdc-chip, mat-list-item, .mat-mdc-list-item, "
            + ".mat-mdc-card-subtitle, [data-pii], .user-name, img.avatar, img[alt*='avatar' i], "
            + "input:not([type=password]):not([type=checkbox]):not([type=radio]):not([type=button]):not([type=submit]) "
            + "{ filter: blur(8px) !important; }";

    private ScreenshotMask() {
    }

    /** True when screenshots must be blurred: always on live, otherwise only when {@code ui.mask=true}. */
    public static boolean enabled() {
        return Config.flag("ui.mask", "live".equalsIgnoreCase(Config.env()));
    }

    /** The CSS to inject: the configured one, or the default blur rules. */
    public static String css() {
        String configured = Config.find("ui.mask.css");
        return configured == null || configured.isBlank() ? DEFAULT_CSS : configured;
    }

    /** JavaScript that adds the blur style to the current page once (the CSS is passed as the first argument). */
    public static String script() {
        return "var s=document.getElementById('" + STYLE_ID + "');"
                + "if(!s){s=document.createElement('style');s.id='" + STYLE_ID + "';(document.head||document.documentElement).appendChild(s);}"
                + "s.textContent=arguments[0];";
    }
}
