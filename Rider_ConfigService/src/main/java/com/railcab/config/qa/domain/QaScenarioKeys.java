package com.railcab.config.qa.domain;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Fills in what the dashboard needs to know about a scenario when the upload did not say: its stable test case key,
 * its module (area) and its sub-module. Also used on read, so scenarios stored before the dashboard existed get the
 * same values. Pure and stateless.
 */
public final class QaScenarioKeys {

    private static final int MAX_SLUG = 100;

    private QaScenarioKeys() {
    }

    /**
     * The scenario with every missing key field derived: the test key is {@code <app>:<screenKey>} when the scenario
     * is a screen test with an app, else {@code <module>:<feature>:<name-slug>}; the module is the first area tag (or
     * {@code general}); the sub-module is the screen key or the feature file name.
     */
    public static QaScenario complete(QaScenario s) {
        List<String> tags = s.tags() == null ? List.of() : s.tags();
        String module = isBlank(s.module()) ? moduleOf(tags) : s.module();
        Optional<String> screen = screenKeyOf(tags);
        String feature = featureBase(s.feature());
        String subModule = isBlank(s.subModule()) ? screen.orElse(feature) : s.subModule();
        String testKey = s.testKey();
        if (isBlank(testKey)) {
            testKey = screen.isPresent() && !isBlank(s.app()) ? s.app() + ":" + screen.get()
                    : module + ":" + feature + ":" + slug(s.name());
        }
        return new QaScenario(s.feature(), s.name(), tags, s.pilotId(), s.status(), s.durationMs(), s.failureMessage(),
                s.tcId(), cut(testKey, QaConstants.MAX_TEST_KEY_LENGTH), s.app(), cut(module, QaConstants.MAX_MODULE_LENGTH),
                cut(subModule, QaConstants.MAX_SUB_MODULE_LENGTH), s.evidence());
    }

    /** The first tag that names an area, without the {@code @}, or {@code general}. */
    public static String moduleOf(List<String> tags) {
        return tags.stream().map(t -> t == null ? "" : t.replaceFirst("^@", "").toLowerCase(Locale.ROOT))
                .filter(QaConstants.MODULE_TAGS::contains).findFirst().orElse(QaConstants.DEFAULT_MODULE);
    }

    /** The screen key of a {@code @screen-<key>} tag. */
    public static Optional<String> screenKeyOf(List<String> tags) {
        return tags.stream().filter(t -> t != null && t.startsWith(QaConstants.TAG_SCREEN_PREFIX)
                && t.length() > QaConstants.TAG_SCREEN_PREFIX.length())
                .map(t -> t.substring(QaConstants.TAG_SCREEN_PREFIX.length())).findFirst();
    }

    /** The feature file name without folders and the {@code .feature} ending. */
    public static String featureBase(String feature) {
        if (isBlank(feature)) {
            return "unknown";
        }
        String name = feature.substring(Math.max(feature.lastIndexOf('/'), feature.lastIndexOf('\\')) + 1);
        return name.endsWith(".feature") ? name.substring(0, name.length() - ".feature".length()) : name;
    }

    /** Lower case words joined by dashes, at most 100 characters. */
    public static String slug(String text) {
        String slug = (text == null ? "" : text).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        slug = slug.isEmpty() ? "scenario" : slug;
        return cut(slug, MAX_SLUG).replaceAll("-+$", "");
    }

    private static String cut(String value, int max) {
        return value.length() > max ? value.substring(0, max) : value;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
