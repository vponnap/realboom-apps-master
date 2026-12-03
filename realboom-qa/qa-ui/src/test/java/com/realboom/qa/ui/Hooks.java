package com.realboom.qa.ui;

import io.cucumber.java.After;
import io.cucumber.java.AfterStep;
import io.cucumber.java.Scenario;
import io.qameta.allure.Allure;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Evidence: a screenshot after every step in the Allure report (personal data blurred where masking is on), and ONE screenshot per
 * scenario for the QA portal: the final state, or the failure screenshot when the scenario failed (see docs/QA_DASHBOARD_DESIGN.md
 * section 11). That one is saved as a file under build/qa-evidence and only a small pointer is attached to the Cucumber result, so the
 * Cucumber JSON stays small; scripts/qa-publish.mjs uploads the file to the DMS.
 */
public class Hooks {
    /** The attachment type the publish script reads. */
    public static final String EVIDENCE_MIME_TYPE = "application/vnd.realboom.evidence+json";
    private static final Path EVIDENCE_DIR = Path.of("build", "qa-evidence");

    private final Browser browser;

    public Hooks(Browser browser) {
        this.browser = browser;
    }

    @AfterStep
    public void screenshot() {
        if (browser.isStarted()) {
            if (ScreenshotMask.enabled() && !mask()) {
                return; // never keep a screenshot that could not be blurred
            }
            byte[] png = ((TakesScreenshot) browser.driver()).getScreenshotAs(OutputType.BYTES);
            Allure.addAttachment("Screen", "image/png", new ByteArrayInputStream(png), ".png");
        }
    }

    /** Blurs personal data on the current page; false when the page refused the script (for example mid-navigation). */
    private boolean mask() {
        try {
            ((JavascriptExecutor) browser.driver()).executeScript(ScreenshotMask.script(), ScreenshotMask.css());
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    @After
    public void closeBrowser(Scenario scenario) {
        try {
            saveEvidence(scenario);
        } finally {
            browser.quit();
        }
    }

    /** Never lets a screenshot problem change the result of the scenario. */
    private void saveEvidence(Scenario scenario) {
        if (!browser.isStarted()) {
            return;
        }
        try {
            if (ScreenshotMask.enabled() && !mask()) {
                return;
            }
            byte[] png = ((TakesScreenshot) browser.driver()).getScreenshotAs(OutputType.BYTES);
            Files.createDirectories(EVIDENCE_DIR);
            String file = UUID.randomUUID() + ".png";
            Files.write(EVIDENCE_DIR.resolve(file), png);
            String kind = scenario.isFailed() ? "FAILURE" : "SCREEN";
            scenario.attach(("{\"file\":\"" + file + "\",\"kind\":\"" + kind + "\"}").getBytes(StandardCharsets.UTF_8), EVIDENCE_MIME_TYPE, "evidence");
        } catch (IOException | RuntimeException e) {
            // the evidence is optional: a missing screenshot must not fail the scenario
        }
    }
}
