package com.realboom.qa.ui;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** Language checks on the staff portal's sign-in page: the page really switches language, Arabic reads right to left, and no raw key shows. */
public class StaffLanguageSteps {
    private static final By SWITCHER = By.cssSelector("button.lang-switcher-btn");
    private static final By SUBMIT = By.cssSelector("button.login-submit");

    /** A translation key shown instead of its text, such as login.heading.title. */
    private static final Pattern RAW_KEY = Pattern.compile("\\b(?:login|nav|shared|common|today)(?:\\.[a-zA-Z][a-zA-Z0-9]*){2,}\\b");

    private final StaffPortalSteps portal;
    private final Browser browser;
    private String englishButtonText;

    public StaffLanguageSteps(StaffPortalSteps portal, Browser browser) {
        this.portal = portal;
        this.browser = browser;
    }

    @Given("I remember the sign-in button text")
    public void rememberButtonText() {
        englishButtonText = buttonText();
        assertThat(englishButtonText).as("the sign-in button text before switching").isNotBlank();
    }

    @When("I switch the language of the sign-in page to {word}")
    public void switchLanguage(String code) {
        WebDriver driver = browser.driver();
        driver.findElement(SWITCHER).click();
        portal.waitFor(d -> !d.findElements(By.cssSelector("button.lang-switcher-item[lang='" + code + "']")).isEmpty());
        driver.findElement(By.cssSelector("button.lang-switcher-item[lang='" + code + "']")).click();
        portal.waitFor(d -> code.equals(htmlAttribute(d, "lang")));
    }

    @When("I reload the page")
    public void reload() {
        browser.driver().navigate().refresh();
        portal.waitFor(d -> !d.findElements(SUBMIT).isEmpty());
    }

    @Then("the page language is {word} and the text direction is {word}")
    public void languageAndDirection(String code, String direction) {
        portal.waitFor(d -> code.equals(htmlAttribute(d, "lang")));
        assertThat(htmlAttribute(browser.driver(), "lang")).as("language of the page").isEqualTo(code);
        assertThat(htmlAttribute(browser.driver(), "dir")).as("text direction of the page").isEqualTo(direction);
    }

    @Then("the sign-in button text has changed")
    public void buttonTextChanged() {
        // The page language flips before the language file has finished loading, so give the new text time to appear.
        try {
            portal.waitFor(d -> !buttonText().isBlank() && !buttonText().equals(englishButtonText));
        } catch (org.openqa.selenium.TimeoutException ignored) {
            // The assertion below reports what the button showed.
        }
        assertThat(buttonText()).as("the sign-in button text in the new language").isNotBlank().isNotEqualTo(englishButtonText);
    }

    @Then("the page shows no translation keys instead of text")
    public void noRawKeys() {
        String text = browser.driver().findElement(By.tagName("body")).getText();
        Matcher matcher = RAW_KEY.matcher(text);
        assertThat(matcher.find() ? matcher.group() : null).as("a translation key shown instead of its text").isNull();
    }

    private String buttonText() {
        return browser.driver().findElement(SUBMIT).getText().trim();
    }

    private static String htmlAttribute(WebDriver driver, String name) {
        String value = driver.findElement(By.tagName("html")).getAttribute(name);
        return value == null ? "" : value;
    }
}
