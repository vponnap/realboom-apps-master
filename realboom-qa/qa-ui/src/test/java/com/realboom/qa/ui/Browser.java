package com.realboom.qa.ui;

import com.realboom.qa.core.Config;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;

import java.time.Duration;

/** One browser per scenario, shared by the steps and the hooks through PicoContainer. */
public class Browser {
    private WebDriver driver;

    public WebDriver driver() {
        if (driver == null) {
            ChromeOptions options = new ChromeOptions();
            if (Config.flag("ui.headless", true)) {
                options.addArguments("--headless=new");
            }
            options.addArguments("--window-size=1440,900", "--disable-gpu", "--no-sandbox", "--disable-dev-shm-usage");
            // Extra Chrome switches for one machine or one environment, separated by semicolons (QA_UI_CHROME_ARGS). For example a local run can keep
            // the browser away from a host that the app under test calls but that must not be reached:
            //   --host-resolver-rules=MAP ops.example.com ~NOTFOUND;--lang=en-US
            String extraArgs = Config.find("ui.chrome.args");
            if (extraArgs != null) {
                options.addArguments(extraArgs.split(";"));
            }
            // Return once the page is parsed instead of waiting for every image, font and tracker to finish: the
            // steps already wait for the elements they need, and a slow third-party request must not fail a run.
            options.setPageLoadStrategy(org.openqa.selenium.PageLoadStrategy.EAGER);
            // Lets the tests read the browser console (script errors a visitor would never see on screen).
            options.setCapability("goog:loggingPrefs", java.util.Map.of("browser", "SEVERE"));
            // On an ARM Linux server Selenium Manager has no Chrome to download. Two ways round that:
            //  1) a browser in a container, reached over the network: set QA_SELENIUM_REMOTE_URL (for example
            //     http://localhost:4444 with the selenium/standalone-chromium image), or
            //  2) Chromium and its driver installed on the machine: set QA_CHROME_BINARY and QA_CHROME_DRIVER.
            String remote = Config.find("selenium.remote.url");
            if (remote != null) {
                driver = remoteDriver(remote, options);
            } else {
                String binary = Config.find("chrome.binary");
                if (binary != null) {
                    options.setBinary(binary);
                }
                String driverPath = Config.find("chrome.driver");
                if (driverPath != null) {
                    System.setProperty("webdriver.chrome.driver", driverPath);
                }
                driver = new ChromeDriver(options);
            }
            driver.manage().timeouts().pageLoadTimeout(Duration.ofSeconds(30));
        }
        return driver;
    }

    private static WebDriver remoteDriver(String url, ChromeOptions options) {
        try {
            return new org.openqa.selenium.remote.RemoteWebDriver(new java.net.URL(url), options);
        } catch (java.net.MalformedURLException e) {
            throw new IllegalStateException("QA_SELENIUM_REMOTE_URL is not a web address: " + url, e);
        }
    }

    public boolean isStarted() {
        return driver != null;
    }

    public void quit() {
        if (driver != null) {
            driver.quit();
            driver = null;
        }
    }
}
