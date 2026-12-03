package com.railcab.config.qa.domain;

import java.util.List;

/**
 * One executed Cucumber scenario.
 *
 * @param feature        feature file name
 * @param name           scenario name
 * @param tags           scenario tags
 * @param pilotId        the pilot tag (for example A10), may be null
 * @param status         PASSED, FAILED or SKIPPED
 * @param durationMs     run time in milliseconds
 * @param failureMessage masked failure text, at most 2000 characters, may be null
 * @param tcId           test case number such as ROU_RW_036, may be null
 * @param testKey        stable test case key (see {@link QaScenarioKeys})
 * @param app            web app of a UI test (for example riderweb), may be null
 * @param module         area of the scenario ({@code uam}, {@code wallet}, ...)
 * @param subModule      screen key (UI) or feature file name (API)
 * @param evidence       the screenshots of the scenario (at most 3), empty when there are none
 */
public record QaScenario(String feature, String name, List<String> tags, String pilotId, String status,
                         long durationMs, String failureMessage, String tcId, String testKey, String app,
                         String module, String subModule, List<QaEvidence> evidence) {

    public QaScenario {
        evidence = evidence == null ? List.of() : List.copyOf(evidence);
    }
}
