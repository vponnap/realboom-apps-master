package com.realboom.qa.ui;

import com.realboom.qa.core.Config;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.logging.LogEntry;
import org.openqa.selenium.logging.LogType;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Opens one screen of a web app and says what is wrong with it. Shared by every app's screen steps (staff portal, customer
 * app), so every app is judged by the same rules: it opens, is not an error page or the sign-in page, shows no untranslated
 * key, and its scripts loaded.
 */
public final class ScreenInspector {
    /** Text a working screen never shows: an error page, a missing route, or a refusal for the (super) admin. */
    private static final List<String> ERROR_TEXTS = List.of(
            "page not found", "cannot get /", "502 bad gateway", "503 service", "something went wrong",
            "access denied", "you do not have permission", "forbidden");

    /** Browser console messages that mean the screen's code could not load; other console noise is only written down. */
    private static final Pattern FATAL_CONSOLE = Pattern.compile(
            "ChunkLoadError|Failed to fetch dynamically imported module|Loading chunk|Uncaught", Pattern.CASE_INSENSITIVE);

    /**
     * A translation key shown as text because its translation is missing (for example {@code nav.items.today}): lower-case
     * words joined by dots, three or more parts. Web addresses, e-mail addresses and numbers do not match.
     */
    private static final Pattern RAW_KEY = Pattern.compile("(?<![\\w@/.-])[a-z][a-zA-Z]{2,}(?:\\.[a-zA-Z][a-zA-Z0-9]*){2,}(?![\\w@/-])");
    /**
     * Java package roots: a screen that shows API data (a stored failure message such as {@code java.lang.AssertionError}, a class name in a
     * log line) is not showing an untranslated key.
     */
    private static final java.util.Set<String> JAVA_PACKAGE_ROOTS = java.util.Set.of("java", "javax", "jakarta", "org", "com", "io", "net", "sun", "jdk");
    private static final Pattern WEB_ADDRESS_END = Pattern.compile("\\.(com|in|net|org|io|co|app|dev|html|json|pdf|csv|png|jpg)$");

    /**
     * A tab grows with every screen it has visited and the browser container has limited memory, so after this many
     * screens the browser is replaced with a fresh one (and signed in again) before it can crash.
     */
    private static final int SCREENS_PER_BROWSER = 25;

    /** Messages that mean the browser tab or session is gone, so every later screen would fail for the same reason. */
    private static final List<String> BROWSER_DEAD = List.of("tab crashed", "invalid session id", "session deleted", "disconnected");

    private final Browser browser;
    private final String baseUrlSetting;
    private final String signInPath;
    private final Runnable startFreshSession;
    private int opened;

    /**
     * @param browser           the scenario's browser
     * @param baseUrlSetting    the setting that holds the app's address (for example {@code ops.web.url})
     * @param signInPath        part of the sign-in page's address; landing there means the session was lost
     * @param startFreshSession starts a new browser session and signs in again (does nothing for public screens)
     */
    public ScreenInspector(Browser browser, String baseUrlSetting, String signInPath, Runnable startFreshSession) {
        this.browser = browser;
        this.baseUrlSetting = baseUrlSetting;
        this.signInPath = signInPath;
        this.startFreshSession = startFreshSession;
    }

    /** Number of screens opened so far. */
    public int opened() {
        return opened;
    }

    /** Opens one screen and returns what is wrong with it, or {@code null} when it is fine. */
    public String inspect(String path, String label) {
        return inspect(path, path, label);
    }

    /**
     * Opens {@code path} and returns what is wrong with the screen, or {@code null} when it is fine. A detail page is opened with a
     * real id in {@code path} but reported under its template ({@code reported}, for example {@code /x/{id}}), so the report always
     * names the same screen and never an individual record.
     */
    public String inspect(String path, String reported, String label) {
        String base = Config.require(baseUrlSetting).replaceAll("/+$", "");
        opened++;
        if (opened > 1 && (opened - 1) % SCREENS_PER_BROWSER == 0) {
            restartBrowser();
        }
        WebDriver driver = browser.driver();
        try {
            load(driver, base + path);
        } catch (RuntimeException e) {
            if (!browserIsDead(e)) {
                return reported + " (" + label + "): did not load - " + firstLine(e.getMessage());
            }
            // The tab crashed: start a new browser, sign in again and give this screen one more try.
            try {
                restartBrowser();
                driver = browser.driver();
                load(driver, base + path);
            } catch (RuntimeException again) {
                return reported + " (" + label + "): did not load - " + firstLine(again.getMessage());
            }
        }
        if (!path.contains(signInPath) && driver.getCurrentUrl().contains(signInPath)) {
            return reported + " (" + label + "): sent to the sign-in page, so the session was lost or the screen refused the user";
        }
        String shown = driver.findElement(By.tagName("body")).getText();
        String text = shown.toLowerCase(Locale.ROOT);
        for (String bad : ERROR_TEXTS) {
            if (text.contains(bad)) {
                return reported + " (" + label + "): shows \"" + bad + "\"";
            }
        }
        String key = rawTranslationKey(shown);
        if (key != null) {
            return reported + " (" + label + "): shows the untranslated key \"" + key + "\"";
        }
        for (LogEntry entry : driver.manage().logs().get(LogType.BROWSER)) {
            if (FATAL_CONSOLE.matcher(entry.getMessage()).find()) {
                return reported + " (" + label + "): browser console - " + firstLine(entry.getMessage());
            }
        }
        return null;
    }

    /** The first translation key visible in the page text, or {@code null}. */
    static String rawTranslationKey(String pageText) {
        var matcher = RAW_KEY.matcher(pageText);
        while (matcher.find()) {
            if (!WEB_ADDRESS_END.matcher(matcher.group()).find() && !JAVA_PACKAGE_ROOTS.contains(matcher.group().substring(0, matcher.group().indexOf('.')))) {
                return matcher.group();
            }
        }
        return null;
    }

    private static void load(WebDriver driver, String url) {
        driver.get(url);
        new WebDriverWait(driver, Duration.ofSeconds(20)).until(
                d -> !d.findElement(By.tagName("body")).getText().isBlank());
        pause(1500);   // let the screen's own data arrive before reading it
    }

    private static boolean browserIsDead(RuntimeException e) {
        String message = e.getMessage() == null ? "" : e.getMessage().toLowerCase(Locale.ROOT);
        return BROWSER_DEAD.stream().anyMatch(message::contains);
    }

    /** Replaces the browser with a new one and signs in again, so the walk carries on with a clean tab. */
    private void restartBrowser() {
        try {
            browser.quit();
        } catch (RuntimeException ignored) {
            // the old browser may already be gone
        }
        startFreshSession.run();
    }

    private static String firstLine(String message) {
        if (message == null) {
            return "";
        }
        String line = message.split("\n", 2)[0];
        return line.length() > 200 ? line.substring(0, 200) + "..." : line;
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
