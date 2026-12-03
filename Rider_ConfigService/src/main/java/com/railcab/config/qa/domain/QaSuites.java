package com.railcab.config.qa.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Works out the suite of a run and of a scenario from Cucumber tags. Pure and stateless. */
public final class QaSuites {

    private QaSuites() {
    }

    /**
     * The suite of a run from its tag filter: SMOKE when it names {@code @smoke}, else REGRESSION when it names
     * {@code @regression}, else OTHER.
     *
     * @param tagFilter the Cucumber tag filter of the run, may be null
     */
    public static String ofRun(String tagFilter) {
        String text = tagFilter == null ? "" : tagFilter.toLowerCase(Locale.ROOT);
        if (text.contains(QaConstants.TAG_SMOKE)) {
            return QaConstants.SUITE_SMOKE;
        }
        return text.contains(QaConstants.TAG_REGRESSION) ? QaConstants.SUITE_REGRESSION : QaConstants.SUITE_OTHER;
    }

    /**
     * The suites a scenario belongs to: one entry per suite tag it carries (a scenario tagged both counts in both),
     * or OTHER when it has neither. In display order.
     */
    public static List<String> ofScenario(List<String> tags) {
        List<String> suites = new ArrayList<>();
        if (tags != null) {
            boolean regression = tags.stream().anyMatch(t -> QaConstants.TAG_REGRESSION.equalsIgnoreCase(t));
            boolean smoke = tags.stream().anyMatch(t -> QaConstants.TAG_SMOKE.equalsIgnoreCase(t));
            if (regression) {
                suites.add(QaConstants.SUITE_REGRESSION);
            }
            if (smoke) {
                suites.add(QaConstants.SUITE_SMOKE);
            }
        }
        if (suites.isEmpty()) {
            suites.add(QaConstants.SUITE_OTHER);
        }
        return suites;
    }
}
