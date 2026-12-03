package com.railcab.config.qa.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings for starting QA runs in Jenkins from the portal ({@code railcab.config.qa.jenkins.*}). Switched off by
 * default. When switched on, every setting the call needs must be present, or the service refuses to start (the token
 * is a secret: set it through the environment or Vault, never in a committed file).
 *
 * @param enabled   whether the portal may start runs
 * @param baseUrl   Jenkins address, for example {@code https://jenkins.example.com}
 * @param user      Jenkins user the API token belongs to
 * @param token     Jenkins API token
 * @param job       job that runs the QA suites (a folder path such as {@code realboom/QA/QA} is allowed)
 * @param uiJob     job for the UI workspace when it is a different one from {@code job}; blank = use {@code job}
 * @param apiJob    job for the API workspace when it is a different one from {@code job}; blank = use {@code job}
 * @param timeout   how long one call to Jenkins may take
 */
@ConfigurationProperties(prefix = "railcab.config.qa.jenkins")
public record QaJenkinsProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("") String baseUrl,
        @DefaultValue("") String user,
        @DefaultValue("") String token,
        @DefaultValue("") String job,
        @DefaultValue("") String uiJob,
        @DefaultValue("") String apiJob,
        @DefaultValue("10s") Duration timeout) {

    public QaJenkinsProperties {
        if (enabled) {
            require(baseUrl, "base-url");
            require(user, "user");
            require(token, "token");
            if (blank(job) && (blank(uiJob) || blank(apiJob))) {
                throw new IllegalStateException(
                        "railcab.config.qa.jenkins.job (or both ui-job and api-job) is required when railcab.config.qa.jenkins.enabled=true");
            }
            if (timeout == null || timeout.isNegative() || timeout.isZero()) {
                throw new IllegalStateException("railcab.config.qa.jenkins.timeout must be positive");
            }
        }
    }

    /** The job that runs a workspace: its own job when one is set, else the shared one. */
    public String jobFor(String workspace) {
        String own = "UI".equals(workspace) ? uiJob : apiJob;
        return blank(own) ? job : own;
    }

    private static void require(String value, String name) {
        if (blank(value)) {
            throw new IllegalStateException(
                    "railcab.config.qa.jenkins." + name + " is required when railcab.config.qa.jenkins.enabled=true");
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
