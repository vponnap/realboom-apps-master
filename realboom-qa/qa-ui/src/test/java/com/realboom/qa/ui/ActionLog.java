package com.realboom.qa.ui;

import io.qameta.allure.Allure;

/**
 * Writes what the test does in plain words, one line per action, so a report reads like the user's journey:
 * {@code Entered Data for: USER NAME is: admin}, {@code Clicked on: LOGIN BUTTON}, {@code Element loaded: HOME PAGE}.
 * Every line is an Allure step (the screenshot after the Cucumber step shows the result). Secrets are never written.
 */
public final class ActionLog {
    private static final String HIDDEN = "***";

    private ActionLog() {
    }

    /** A value typed into a field; pass {@code secret = true} for passwords, OTPs and PINs. */
    public static void entered(String field, String value, boolean secret) {
        Allure.step("Entered Data for: " + field.toUpperCase() + " is: " + (secret ? HIDDEN : value));
    }

    public static void clicked(String element) {
        Allure.step("Clicked on: " + element.toUpperCase());
    }

    public static void loaded(String element) {
        Allure.step("Element loaded: " + element.toUpperCase());
    }

    public static void opened(String url) {
        Allure.step("Launching the application for the URL: " + url);
    }
}
